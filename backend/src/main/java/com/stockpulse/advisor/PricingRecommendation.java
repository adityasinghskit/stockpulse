package com.stockpulse.advisor;

import com.stockpulse.common.PriceDirection;
import java.math.BigDecimal;

/** A strategy's pricing output. Untrusted until it passes {@link RecommendationValidator}. */
public record PricingRecommendation(BigDecimal recommendedPrice, PriceDirection direction, double confidence,
                                    String reasoning) {
}
