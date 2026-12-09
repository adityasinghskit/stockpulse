package com.stockpulse.suggestion;

import com.stockpulse.advisor.PricingAdvice;
import com.stockpulse.advisor.PricingRecommendation;
import com.stockpulse.common.PriceDirection;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "pricing_suggestions")
public class PricingSuggestion extends Suggestion {

    /** Price at the time of the suggestion, so a reviewer sees what it was based on. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal currentPrice;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal recommendedPrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PriceDirection direction;

    protected PricingSuggestion() {
    }

    private PricingSuggestion(Product product, PricingAdvice advice, TriggerReason trigger) {
        super(product, advice.recommendation().confidence(), advice.recommendation().reasoning(), trigger,
                advice.strategyName(), advice.fallbackReason());
        PricingRecommendation rec = advice.recommendation();
        this.currentPrice = product.getCurrentPrice();
        this.recommendedPrice = rec.recommendedPrice();
        this.direction = rec.direction();
    }

    public static PricingSuggestion pending(Product product, PricingAdvice advice, TriggerReason trigger) {
        return new PricingSuggestion(product, advice, trigger);
    }

    public BigDecimal getCurrentPrice() { return currentPrice; }
    public BigDecimal getRecommendedPrice() { return recommendedPrice; }
    public PriceDirection getDirection() { return direction; }
}
