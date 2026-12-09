package com.stockpulse.advisor.rule;

import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.advisor.ReorderRecommendation;
import com.stockpulse.advisor.ReorderStrategy;
import org.springframework.stereotype.Component;

/** Deterministic reorder baseline and fallback: quantity = (threshold x 3) - stock, minimum 1. */
@Component
public class RuleReorderStrategy implements ReorderStrategy {

    public static final String NAME = "rule";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public ReorderRecommendation recommendReorder(AdvisorContext c) {
        int quantity = c.baselineReorderQuantity();
        return new ReorderRecommendation(quantity, null, 0.5,
                "Rule: order (threshold %d x 3) - stock %d = %d units to restore three times the reorder threshold."
                        .formatted(c.reorderThreshold(), c.stockLevel(), quantity));
    }
}
