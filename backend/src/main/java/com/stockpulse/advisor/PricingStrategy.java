package com.stockpulse.advisor;

/**
 * Pricing contract. Implementations are Spring beans; registering a new one (e.g. a sprint 2
 * CompetitorAwareStrategy) makes it selectable at runtime with no other code change.
 */
public interface PricingStrategy {

    /** Stable name used to select the strategy at runtime, e.g. "rule" or "ai". */
    String name();

    PricingRecommendation recommendPricing(AdvisorContext context);
}
