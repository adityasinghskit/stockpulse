package com.stockpulse.advisor;

/**
 * A validated recommendation plus where it came from.
 *
 * @param strategyName   the strategy that produced the recommendation
 * @param fallbackReason why the active strategy was replaced by the rule fallback; null if it was not
 */
public record PricingAdvice(PricingRecommendation recommendation, String strategyName, String fallbackReason) {
}
