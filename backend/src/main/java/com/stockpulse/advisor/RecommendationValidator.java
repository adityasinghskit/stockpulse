package com.stockpulse.advisor;

import com.stockpulse.common.PriceDirection;
import com.stockpulse.config.StockpulseProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Deterministic guardrails on strategy output. {@code validate*} rejects bad output (which
 * sends the caller to the rule fallback); {@code clamp*} forces a fallback result into bounds,
 * because the fallback itself must never be dropped.
 */
@Component
public class RecommendationValidator {

    private static final Logger log = LoggerFactory.getLogger(RecommendationValidator.class);
    static final int MAX_REASONING_LENGTH = 2000;

    private final StockpulseProperties.Guardrails guardrails;

    public RecommendationValidator(StockpulseProperties props) {
        this.guardrails = props.guardrails();
    }

    public PricingRecommendation validatePricing(AdvisorContext c, PricingRecommendation rec) {
        if (rec == null || rec.recommendedPrice() == null) throw invalid("no recommended price");
        BigDecimal price = rec.recommendedPrice().setScale(2, RoundingMode.HALF_UP);
        if (price.signum() <= 0) throw invalid("non-positive price " + price);

        BigDecimal min = minPrice(c);
        BigDecimal max = maxPrice(c);
        if (price.compareTo(min) < 0 || price.compareTo(max) > 0) {
            throw invalid("price %s outside the allowed band [%s, %s] around current %s"
                    .formatted(price, min, max, c.currentPrice()));
        }
        BigDecimal floor = c.marginFloorPrice();
        if (floor != null && price.compareTo(floor) < 0) {
            throw invalid("price %s is below the margin floor %s".formatted(price, floor));
        }

        PriceDirection direction = directionOf(c.currentPrice(), price);
        if (rec.direction() != null && rec.direction() != direction) {
            log.warn("Strategy said {} but {} -> {} is {}; using the computed direction",
                    rec.direction(), c.currentPrice(), price, direction);
        }
        return new PricingRecommendation(price, direction, confidence(rec.confidence()), reasoning(rec.reasoning()));
    }

    public ReorderRecommendation validateReorder(AdvisorContext c, ReorderRecommendation rec) {
        if (rec == null) throw invalid("no reorder recommendation");
        int max = maxReorderQuantity(c);
        if (rec.recommendedQuantity() < 1 || rec.recommendedQuantity() > max) {
            throw invalid("reorder quantity %d outside [1, %d]".formatted(rec.recommendedQuantity(), max));
        }
        Integer lead = rec.leadTimeDays();
        if (lead != null && (lead < 1 || lead > guardrails.maxLeadTimeDays())) {
            throw invalid("lead time %d days outside [1, %d]".formatted(lead, guardrails.maxLeadTimeDays()));
        }
        return new ReorderRecommendation(rec.recommendedQuantity(), lead == null ? guardrails.defaultLeadTimeDays() : lead,
                confidence(rec.confidence()), reasoning(rec.reasoning()));
    }

    /** Forces a fallback pricing result into bounds instead of rejecting it. */
    public PricingRecommendation clampPricing(AdvisorContext c, PricingRecommendation rec) {
        BigDecimal price = rec.recommendedPrice().setScale(2, RoundingMode.HALF_UP);
        price = price.max(minPrice(c)).min(maxPrice(c));
        BigDecimal floor = c.marginFloorPrice();
        if (floor != null) price = price.max(floor);
        return new PricingRecommendation(price, directionOf(c.currentPrice(), price),
                confidence(rec.confidence()), reasoning(rec.reasoning()));
    }

    public ReorderRecommendation clampReorder(AdvisorContext c, ReorderRecommendation rec) {
        int quantity = Math.max(1, Math.min(rec.recommendedQuantity(), maxReorderQuantity(c)));
        Integer lead = rec.leadTimeDays() == null ? guardrails.defaultLeadTimeDays()
                : Math.max(1, Math.min(rec.leadTimeDays(), guardrails.maxLeadTimeDays()));
        return new ReorderRecommendation(quantity, lead, confidence(rec.confidence()), reasoning(rec.reasoning()));
    }

    public BigDecimal minPrice(AdvisorContext c) {
        return c.currentPrice().multiply(guardrails.minPriceRatio()).setScale(2, RoundingMode.CEILING);
    }

    public BigDecimal maxPrice(AdvisorContext c) {
        return c.currentPrice().multiply(guardrails.maxPriceRatio()).setScale(2, RoundingMode.FLOOR);
    }

    public int maxReorderQuantity(AdvisorContext c) {
        return Math.max(10, c.reorderThreshold() * guardrails.maxReorderMultiplier());
    }

    static PriceDirection directionOf(BigDecimal current, BigDecimal recommended) {
        int cmp = recommended.compareTo(current.setScale(2, RoundingMode.HALF_UP));
        return cmp > 0 ? PriceDirection.INCREASE : cmp < 0 ? PriceDirection.DECREASE : PriceDirection.HOLD;
    }

    private static double confidence(double value) {
        if (Double.isNaN(value)) throw invalid("confidence is not a number");
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static String reasoning(String text) {
        if (text == null || text.isBlank()) throw invalid("reasoning is empty");
        String trimmed = text.strip();
        return trimmed.length() <= MAX_REASONING_LENGTH ? trimmed : trimmed.substring(0, MAX_REASONING_LENGTH - 1) + "…";
    }

    private static InvalidRecommendationException invalid(String message) {
        return new InvalidRecommendationException(message);
    }
}
