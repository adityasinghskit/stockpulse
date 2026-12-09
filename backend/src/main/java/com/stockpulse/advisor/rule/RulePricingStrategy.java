package com.stockpulse.advisor.rule;

import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.advisor.PricingRecommendation;
import com.stockpulse.advisor.PricingStrategy;
import com.stockpulse.common.PriceDirection;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Deterministic pricing baseline and the fallback for every other strategy:
 * low stock → +10%, velocity above 2x the category peer average → +5%, otherwise HOLD.
 */
@Component
public class RulePricingStrategy implements PricingStrategy {

    public static final String NAME = "rule";
    private static final BigDecimal LOW_STOCK_UPLIFT = new BigDecimal("1.10");
    private static final BigDecimal HIGH_DEMAND_UPLIFT = new BigDecimal("1.05");
    private static final double HIGH_DEMAND_MULTIPLE = 2.0;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public PricingRecommendation recommendPricing(AdvisorContext c) {
        BigDecimal current = c.currentPrice();
        if (c.belowReorderThreshold()) {
            return new PricingRecommendation(scale(current.multiply(LOW_STOCK_UPLIFT)), PriceDirection.INCREASE, 0.6,
                    "Rule: stock %d is below the reorder threshold %d, so raise the price 10%% to slow sell-through until replenishment."
                            .formatted(c.stockLevel(), c.reorderThreshold()));
        }
        Double multiple = c.velocityMultiple();
        if (multiple != null && multiple > HIGH_DEMAND_MULTIPLE) {
            return new PricingRecommendation(scale(current.multiply(HIGH_DEMAND_UPLIFT)), PriceDirection.INCREASE, 0.55,
                    "Rule: demand of %d orders/24h is %.1fx the category average (%.1f), so raise the price 5%%."
                            .formatted(c.demandVelocity(), multiple, c.peerAverageVelocity()));
        }
        return new PricingRecommendation(scale(current), PriceDirection.HOLD, 0.5,
                "Rule: stock is at or above the reorder threshold and demand is not more than 2x the category average, so hold the price.");
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
