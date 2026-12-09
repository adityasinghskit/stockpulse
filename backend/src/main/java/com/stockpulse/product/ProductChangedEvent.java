package com.stockpulse.product;

import com.stockpulse.common.ChangeType;

/**
 * Published after any change to a product's stock or demand. The product module only
 * reports what changed; the agent module decides whether it is a signal worth acting on.
 */
public record ProductChangedEvent(String productId,
                                  ChangeType changeType,
                                  int previousStock,
                                  int newStock,
                                  int previousVelocity,
                                  int newVelocity) {

    public boolean velocityIncreased() {
        return newVelocity > previousVelocity;
    }
}
