package com.stockpulse.suggestion;

import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.advisor.PricingAdvice;
import com.stockpulse.advisor.RecommendationService;
import com.stockpulse.advisor.ReorderAdvice;
import com.stockpulse.common.NotFoundException;
import com.stockpulse.common.ProductStatus;
import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.Product;
import com.stockpulse.product.ProductRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Turns a (product, trigger) into a persisted PENDING suggestion. Shared by the on-demand
 * HTTP endpoints and the agent loop.
 *
 * <p>Order of work: cheap duplicate check → strategy call (no DB transaction held while the
 * LLM thinks) → short write transaction. The partial unique index is the real idempotency
 * guard; a concurrent duplicate fails the insert and is skipped.
 *
 * <p>Re-requesting a MANUAL suggestion supersedes the previous pending MANUAL one, since a
 * merchandiser asking again wants a fresh answer.
 */
@Service
public class SuggestionGenerationService {

    private static final Logger log = LoggerFactory.getLogger(SuggestionGenerationService.class);

    private final ProductRepository products;
    private final PricingSuggestionRepository pricingRepo;
    private final ReorderSuggestionRepository reorderRepo;
    private final AdvisorContextFactory contexts;
    private final RecommendationService advisor;
    private final TransactionTemplate tx;

    public SuggestionGenerationService(ProductRepository products, PricingSuggestionRepository pricingRepo,
                                       ReorderSuggestionRepository reorderRepo, AdvisorContextFactory contexts,
                                       RecommendationService advisor, TransactionTemplate tx) {
        this.products = products;
        this.pricingRepo = pricingRepo;
        this.reorderRepo = reorderRepo;
        this.contexts = contexts;
        this.advisor = advisor;
        this.tx = tx;
    }

    public Optional<PricingSuggestion> generatePricing(String productId, TriggerReason trigger) {
        if (alreadyQueued(productId, trigger, true)) {
            log.info("Skip pricing for {} ({}): a PENDING suggestion already exists", productId, trigger);
            return Optional.empty();
        }
        AdvisorContext context = contexts.build(productId, trigger);
        PricingAdvice advice = advisor.advisePricing(context);
        try {
            return Optional.ofNullable(tx.execute(status -> {
                Product product = loadProduct(productId);
                if (trigger == TriggerReason.MANUAL) {
                    pricingRepo.findByProduct_IdAndTriggerReasonAndStatus(productId, trigger, SuggestionStatus.PENDING)
                            .forEach(Suggestion::supersede);
                    pricingRepo.flush(); // the old row must leave PENDING before the insert hits the unique index
                }
                PricingSuggestion saved = pricingRepo.saveAndFlush(PricingSuggestion.pending(product, advice, trigger));
                markReviewPending(product);
                log.info("Queued pricing suggestion {} for {} ({}, strategy={}{}): {} -> {}", saved.getId(), productId,
                        trigger, advice.strategyName(), fallbackNote(advice.fallbackReason()),
                        saved.getCurrentPrice(), saved.getRecommendedPrice());
                return saved;
            }));
        } catch (DataIntegrityViolationException duplicate) {
            log.info("Skip pricing for {} ({}): concurrent trigger already queued one", productId, trigger);
            return Optional.empty();
        }
    }

    public Optional<ReorderSuggestion> generateReorder(String productId, TriggerReason trigger) {
        if (alreadyQueued(productId, trigger, false)) {
            log.info("Skip reorder for {} ({}): a PENDING suggestion already exists", productId, trigger);
            return Optional.empty();
        }
        AdvisorContext context = contexts.build(productId, trigger);
        ReorderAdvice advice = advisor.adviseReorder(context);
        try {
            return Optional.ofNullable(tx.execute(status -> {
                Product product = loadProduct(productId);
                if (trigger == TriggerReason.MANUAL) {
                    reorderRepo.findByProduct_IdAndTriggerReasonAndStatus(productId, trigger, SuggestionStatus.PENDING)
                            .forEach(Suggestion::supersede);
                    reorderRepo.flush();
                }
                ReorderSuggestion saved = reorderRepo.saveAndFlush(ReorderSuggestion.pending(product, advice, trigger));
                markReviewPending(product);
                log.info("Queued reorder suggestion {} for {} ({}, strategy={}{}): {} units", saved.getId(), productId,
                        trigger, advice.strategyName(), fallbackNote(advice.fallbackReason()),
                        saved.getRecommendedQuantity());
                return saved;
            }));
        } catch (DataIntegrityViolationException duplicate) {
            log.info("Skip reorder for {} ({}): concurrent trigger already queued one", productId, trigger);
            return Optional.empty();
        }
    }

    /**
     * Cheap pre-check so we don't pay for an LLM call whose result would be a duplicate.
     * MANUAL is never skipped. INITIAL is skipped if anything at all is pending for the product.
     */
    private boolean alreadyQueued(String productId, TriggerReason trigger, boolean pricing) {
        if (trigger == TriggerReason.MANUAL) return false;
        if (trigger == TriggerReason.INITIAL) {
            return pricing ? pricingRepo.existsByProduct_IdAndStatus(productId, SuggestionStatus.PENDING)
                    : reorderRepo.existsByProduct_IdAndStatus(productId, SuggestionStatus.PENDING);
        }
        return pricing
                ? pricingRepo.existsByProduct_IdAndTriggerReasonAndStatus(productId, trigger, SuggestionStatus.PENDING)
                : reorderRepo.existsByProduct_IdAndTriggerReasonAndStatus(productId, trigger, SuggestionStatus.PENDING);
    }

    private Product loadProduct(String productId) {
        return products.findById(productId).orElseThrow(() -> new NotFoundException("Product not found: " + productId));
    }

    /** Status-only update that does not bump the product version (see ProductRepository#updateStatus). */
    private void markReviewPending(Product product) {
        products.updateStatus(product.getId(), ProductStatus.derive(product.getStockLevel(), true));
    }

    private static String fallbackNote(String reason) {
        return reason == null ? "" : ", fallback: " + reason;
    }
}
