package com.stockpulse.suggestion.dto;

import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.suggestion.ReorderSuggestion;
import java.time.Instant;

public record ReorderSuggestionResponse(Long id, String productId, String sku, String productName, int currentStock,
                                        int recommendedQuantity, int leadTimeDays, double confidence, String reasoning,
                                        SuggestionStatus status, TriggerReason triggerReason, String strategyName,
                                        String fallbackReason, Instant createdAt, Instant decidedAt) {

    public static ReorderSuggestionResponse from(ReorderSuggestion s) {
        return new ReorderSuggestionResponse(s.getId(), s.getProduct().getId(), s.getProduct().getSku(),
                s.getProduct().getName(), s.getCurrentStock(), s.getRecommendedQuantity(), s.getLeadTimeDays(),
                s.getConfidence(), s.getReasoning(), s.getStatus(), s.getTriggerReason(), s.getStrategyName(),
                s.getFallbackReason(), s.getCreatedAt(), s.getDecidedAt());
    }
}
