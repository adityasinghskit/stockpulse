package com.stockpulse.advisor;

/** Reorder contract; same registration model as {@link PricingStrategy}. */
public interface ReorderStrategy {

    String name();

    ReorderRecommendation recommendReorder(AdvisorContext context);
}
