package com.stockpulse.advisor;

import static org.assertj.core.api.Assertions.assertThat;

import com.stockpulse.advisor.rule.RulePricingStrategy;
import com.stockpulse.advisor.rule.RuleReorderStrategy;
import com.stockpulse.common.PriceDirection;
import org.junit.jupiter.api.Test;

class RuleStrategiesTest {

    private final RulePricingStrategy pricing = new RulePricingStrategy();
    private final RuleReorderStrategy reorder = new RuleReorderStrategy();

    @Test
    void lowStockRaisesTenPercent() {
        var rec = pricing.recommendPricing(TestContexts.context("24.99", 8, 15, 1, 5.0));
        assertThat(rec.recommendedPrice()).isEqualByComparingTo("27.49");
        assertThat(rec.direction()).isEqualTo(PriceDirection.INCREASE);
    }

    @Test
    void highDemandRaisesFivePercentOtherwiseHold() {
        assertThat(pricing.recommendPricing(TestContexts.context("100.00", 50, 10, 11, 5.0)).recommendedPrice())
                .isEqualByComparingTo("105.00");
        assertThat(pricing.recommendPricing(TestContexts.context("100.00", 50, 10, 10, 5.0)).direction())
                .isEqualTo(PriceDirection.HOLD);
    }

    @Test
    void reorderBaselineIsThreeTimesThresholdMinusStockWithMinimumOne() {
        assertThat(reorder.recommendReorder(TestContexts.context("10", 8, 15, 1, 1.0)).recommendedQuantity())
                .isEqualTo(37);
        assertThat(reorder.recommendReorder(TestContexts.context("10", 100, 15, 1, 1.0)).recommendedQuantity())
                .isEqualTo(1);
    }
}
