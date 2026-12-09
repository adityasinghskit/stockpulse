package com.stockpulse.config.dto;

import java.util.Set;

public record StrategyConfigResponse(String pricing, String reorder, Set<String> availablePricing,
                                     Set<String> availableReorder, boolean llmConfigured) {
}
