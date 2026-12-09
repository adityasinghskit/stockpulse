package com.stockpulse.suggestion;

import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.product.PendingSuggestionLookup;
import org.springframework.stereotype.Component;

@Component
class PendingSuggestionLookupImpl implements PendingSuggestionLookup {

    private final PricingSuggestionRepository pricing;
    private final ReorderSuggestionRepository reorder;

    PendingSuggestionLookupImpl(PricingSuggestionRepository pricing, ReorderSuggestionRepository reorder) {
        this.pricing = pricing;
        this.reorder = reorder;
    }

    @Override
    public boolean hasPending(String productId) {
        return pricing.existsByProduct_IdAndStatus(productId, SuggestionStatus.PENDING)
                || reorder.existsByProduct_IdAndStatus(productId, SuggestionStatus.PENDING);
    }
}
