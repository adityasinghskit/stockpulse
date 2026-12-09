package com.stockpulse.common;

public enum ProductStatus {
    ACTIVE, PRICE_REVIEW_PENDING, OUT_OF_STOCK;

    /** Single source of truth for product status: stock-out wins, then pending review. */
    public static ProductStatus derive(int stockLevel, boolean hasPendingSuggestions) {
        if (stockLevel == 0) return OUT_OF_STOCK;
        return hasPendingSuggestions ? PRICE_REVIEW_PENDING : ACTIVE;
    }
}
