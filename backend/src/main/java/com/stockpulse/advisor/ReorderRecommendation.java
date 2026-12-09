package com.stockpulse.advisor;

/** A strategy's reorder output. {@code leadTimeDays} may be null when the strategy has no view. */
public record ReorderRecommendation(int recommendedQuantity, Integer leadTimeDays, double confidence,
                                    String reasoning) {
}
