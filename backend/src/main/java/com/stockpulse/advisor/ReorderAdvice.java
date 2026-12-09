package com.stockpulse.advisor;

/** See {@link PricingAdvice}. */
public record ReorderAdvice(ReorderRecommendation recommendation, String strategyName, String fallbackReason) {
}
