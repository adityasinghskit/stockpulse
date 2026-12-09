package com.stockpulse.advisor;

import com.stockpulse.common.Category;
import com.stockpulse.common.TriggerReason;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Everything a strategy may use to make a recommendation. A plain snapshot, so strategies
 * never touch repositories and behave the same from the HTTP path and the async loop.
 *
 * @param peerAverageVelocity average velocity of the other products in the category, or null if none
 */
public record AdvisorContext(String productId,
                             String sku,
                             String productName,
                             Category category,
                             BigDecimal currentPrice,
                             int stockLevel,
                             int reorderThreshold,
                             int demandVelocity,
                             Double peerAverageVelocity,
                             TriggerReason trigger,
                             BigDecimal costPrice,
                             BigDecimal marginFloor) {

    public boolean belowReorderThreshold() {
        return stockLevel < reorderThreshold;
    }

    /** Velocity as a multiple of the peer average; null when there is no usable baseline. */
    public Double velocityMultiple() {
        if (peerAverageVelocity == null || peerAverageVelocity <= 0) return null;
        return demandVelocity / peerAverageVelocity;
    }

    /** Days the current stock lasts at current velocity (orders per 24h); null when there is no demand. */
    public Double daysOfCover() {
        if (demandVelocity <= 0) return null;
        return (double) stockLevel / demandVelocity;
    }

    /** The brief's baseline reorder policy: (threshold x 3) - stock, minimum 1. */
    public int baselineReorderQuantity() {
        return Math.max(1, reorderThreshold * 3 - stockLevel);
    }

    /** Lowest price allowed by the sprint 2 margin floor, or null when cost or floor is unknown. */
    public BigDecimal marginFloorPrice() {
        if (costPrice == null || marginFloor == null) return null;
        return costPrice.multiply(BigDecimal.ONE.add(marginFloor)).setScale(2, RoundingMode.CEILING);
    }
}
