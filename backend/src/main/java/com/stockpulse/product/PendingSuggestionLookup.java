package com.stockpulse.product;

/**
 * Port the product module uses to derive its status, implemented by the suggestion
 * module. Keeps the dependency pointing one way (suggestion -> product).
 */
public interface PendingSuggestionLookup {

    boolean hasPending(String productId);
}
