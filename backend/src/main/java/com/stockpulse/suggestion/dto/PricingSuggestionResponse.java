package com.stockpulse.suggestion.dto;

import com.stockpulse.common.PriceDirection;
import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.suggestion.PricingSuggestion;
import java.math.BigDecimal;
import java.time.Instant;

public record PricingSuggestionResponse(Long id, String productId, String sku, String productName,
                                        BigDecimal currentPrice, BigDecimal recommendedPrice, PriceDirection direction,
                                        double confidence, String reasoning, SuggestionStatus status,
                                        TriggerReason triggerReason, String strategyName, String fallbackReason,
                                        Instant createdAt, Instant decidedAt) {

    public static PricingSuggestionResponse from(PricingSuggestion s) {
        return new PricingSuggestionResponse(s.getId(), s.getProduct().getId(), s.getProduct().getSku(),
                s.getProduct().getName(), s.getCurrentPrice(), s.getRecommendedPrice(), s.getDirection(),
                s.getConfidence(), s.getReasoning(), s.getStatus(), s.getTriggerReason(), s.getStrategyName(),
                s.getFallbackReason(), s.getCreatedAt(), s.getDecidedAt());
    }
}
