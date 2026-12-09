package com.stockpulse.suggestion;

import com.stockpulse.advisor.ReorderAdvice;
import com.stockpulse.advisor.ReorderRecommendation;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.Product;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "reorder_suggestions")
public class ReorderSuggestion extends Suggestion {

    /** Stock at the time of the suggestion. */
    private int currentStock;
    private int recommendedQuantity;
    private int leadTimeDays;

    protected ReorderSuggestion() {
    }

    private ReorderSuggestion(Product product, ReorderAdvice advice, TriggerReason trigger) {
        super(product, advice.recommendation().confidence(), advice.recommendation().reasoning(), trigger,
                advice.strategyName(), advice.fallbackReason());
        ReorderRecommendation rec = advice.recommendation();
        this.currentStock = product.getStockLevel();
        this.recommendedQuantity = rec.recommendedQuantity();
        this.leadTimeDays = rec.leadTimeDays();
    }

    public static ReorderSuggestion pending(Product product, ReorderAdvice advice, TriggerReason trigger) {
        return new ReorderSuggestion(product, advice, trigger);
    }

    public int getCurrentStock() { return currentStock; }
    public int getRecommendedQuantity() { return recommendedQuantity; }
    public int getLeadTimeDays() { return leadTimeDays; }
}
