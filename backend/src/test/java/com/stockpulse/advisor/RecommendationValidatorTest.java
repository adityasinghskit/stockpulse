package com.stockpulse.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.common.Category;
import com.stockpulse.common.PriceDirection;
import com.stockpulse.common.TriggerReason;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RecommendationValidatorTest {

    private final RecommendationValidator validator = new RecommendationValidator(TestContexts.props());
    private final AdvisorContext ctx = TestContexts.context("50.00", 5, 15, 10, 5.0);

    @Test
    void recomputesDirectionAndRoundsPrice() {
        var rec = validator.validatePricing(ctx,
                new PricingRecommendation(new BigDecimal("54.999"), PriceDirection.DECREASE, 0.8, " raise "));
        assertThat(rec.recommendedPrice()).isEqualByComparingTo("55.00");
        assertThat(rec.direction()).isEqualTo(PriceDirection.INCREASE);
        assertThat(rec.reasoning()).isEqualTo("raise");
    }

    @Test
    void rejectsAbsurdAndNonPositivePrices() {
        assertThatThrownBy(() -> validator.validatePricing(ctx,
                new PricingRecommendation(new BigDecimal("999999"), null, 0.9, "x")))
                .isInstanceOf(InvalidRecommendationException.class).hasMessageContaining("outside");
        assertThatThrownBy(() -> validator.validatePricing(ctx,
                new PricingRecommendation(BigDecimal.ZERO, null, 0.9, "x")))
                .isInstanceOf(InvalidRecommendationException.class).hasMessageContaining("non-positive");
    }

    @Test
    void enforcesMarginFloorWhenCostIsKnown() {
        var withCost = new AdvisorContext("PRD-1", "SKU-1", "Test", Category.HOME, new BigDecimal("50.00"), 5, 15, 1,
                2.0, TriggerReason.INVENTORY_LOW, new BigDecimal("40.00"), new BigDecimal("0.20"));
        assertThatThrownBy(() -> validator.validatePricing(withCost,
                new PricingRecommendation(new BigDecimal("45.00"), null, 0.7, "clear")))
                .hasMessageContaining("margin floor");
        assertThat(validator.clampPricing(withCost,
                new PricingRecommendation(new BigDecimal("45.00"), null, 0.7, "clear")).recommendedPrice())
                .isEqualByComparingTo("48.00");
    }

    @Test
    void clampsConfidenceAndRejectsBadReorderQuantities() {
        var rec = validator.validateReorder(ctx, new ReorderRecommendation(40, null, 1.7, "order"));
        assertThat(rec.confidence()).isEqualTo(1.0);
        assertThat(rec.leadTimeDays()).isEqualTo(7);
        assertThatThrownBy(() -> validator.validateReorder(ctx, new ReorderRecommendation(0, 5, 0.5, "x")))
                .isInstanceOf(InvalidRecommendationException.class);
        assertThatThrownBy(() -> validator.validateReorder(ctx, new ReorderRecommendation(100_000, 5, 0.5, "x")))
                .isInstanceOf(InvalidRecommendationException.class);
    }
}
