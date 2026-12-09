package com.stockpulse.suggestion;

import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.suggestion.dto.PricingSuggestionResponse;
import com.stockpulse.suggestion.dto.ReorderSuggestionResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the review queue. Filters by product, by status, or both. */
@Service
@Transactional(readOnly = true)
public class SuggestionQueryService {

    private final PricingSuggestionRepository pricingRepo;
    private final ReorderSuggestionRepository reorderRepo;

    public SuggestionQueryService(PricingSuggestionRepository pricingRepo, ReorderSuggestionRepository reorderRepo) {
        this.pricingRepo = pricingRepo;
        this.reorderRepo = reorderRepo;
    }

    public List<PricingSuggestionResponse> pricing(SuggestionStatus status, String productId) {
        List<PricingSuggestion> found = productId != null ? pricingRepo.findByProductWithProduct(productId)
                : status != null ? pricingRepo.findByStatusWithProduct(status)
                : pricingRepo.findRecentWithProduct();
        return found.stream()
                .filter(s -> status == null || s.getStatus() == status)
                .map(PricingSuggestionResponse::from)
                .toList();
    }

    public List<ReorderSuggestionResponse> reorder(SuggestionStatus status, String productId) {
        List<ReorderSuggestion> found = productId != null ? reorderRepo.findByProductWithProduct(productId)
                : status != null ? reorderRepo.findByStatusWithProduct(status)
                : reorderRepo.findRecentWithProduct();
        return found.stream()
                .filter(s -> status == null || s.getStatus() == status)
                .map(ReorderSuggestionResponse::from)
                .toList();
    }
}
