package com.stockpulse.suggestion;

import com.stockpulse.common.ChangeType;
import com.stockpulse.common.NotFoundException;
import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.product.PendingSuggestionLookup;
import com.stockpulse.product.Product;
import com.stockpulse.product.ProductService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The human checkpoint. Prices and stock change only here, and only on ACCEPT, in one
 * transaction with the status change. Accepting one suggestion supersedes the other pending
 * suggestions of the same type for that product, because they were computed against the
 * old price or stock.
 */
@Service
@Transactional
public class SuggestionDecisionService {

    private final PricingSuggestionRepository pricingRepo;
    private final ReorderSuggestionRepository reorderRepo;
    private final ProductService productService;
    private final PendingSuggestionLookup pending;

    public SuggestionDecisionService(PricingSuggestionRepository pricingRepo, ReorderSuggestionRepository reorderRepo,
                                     ProductService productService, PendingSuggestionLookup pending) {
        this.pricingRepo = pricingRepo;
        this.reorderRepo = reorderRepo;
        this.productService = productService;
        this.pending = pending;
    }

    public PricingSuggestion decidePricing(Long id, SuggestionStatus decision) {
        PricingSuggestion suggestion = pricingRepo.findWithProductById(id)
                .orElseThrow(() -> new NotFoundException("Pricing suggestion not found: " + id));
        Product product = suggestion.getProduct();
        switch (requireDecision(decision)) {
            case ACCEPTED -> {
                suggestion.accept();
                product.applyPrice(suggestion.getRecommendedPrice());
                pricingRepo.findByProduct_IdAndStatus(product.getId(), SuggestionStatus.PENDING).stream()
                        .filter(other -> !other.getId().equals(id))
                        .forEach(Suggestion::supersede);
            }
            case REJECTED -> suggestion.reject();
            default -> throw new IllegalStateException();
        }
        product.refreshStatus(pending.hasPending(product.getId()));
        return suggestion;
    }

    public ReorderSuggestion decideReorder(Long id, SuggestionStatus decision) {
        ReorderSuggestion suggestion = reorderRepo.findWithProductById(id)
                .orElseThrow(() -> new NotFoundException("Reorder suggestion not found: " + id));
        Product product = suggestion.getProduct();
        switch (requireDecision(decision)) {
            case ACCEPTED -> {
                suggestion.accept();
                reorderRepo.findByProduct_IdAndStatus(product.getId(), SuggestionStatus.PENDING).stream()
                        .filter(other -> !other.getId().equals(id))
                        .forEach(Suggestion::supersede);
                int previousStock = product.getStockLevel();
                product.receiveInbound(suggestion.getRecommendedQuantity());
                // Records the INBOUND ledger row, refreshes status and lets the loop re-evaluate.
                productService.afterStockChange(product, previousStock, product.getDemandVelocity(), ChangeType.INBOUND);
            }
            case REJECTED -> {
                suggestion.reject();
                product.refreshStatus(pending.hasPending(product.getId()));
            }
            default -> throw new IllegalStateException();
        }
        return suggestion;
    }

    private static SuggestionStatus requireDecision(SuggestionStatus decision) {
        if (decision != SuggestionStatus.ACCEPTED && decision != SuggestionStatus.REJECTED) {
            throw new IllegalArgumentException("status must be ACCEPTED or REJECTED");
        }
        return decision;
    }
}
