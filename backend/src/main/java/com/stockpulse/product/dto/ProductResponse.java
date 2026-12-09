package com.stockpulse.product.dto;

import com.stockpulse.common.Category;
import com.stockpulse.common.ProductStatus;
import com.stockpulse.product.Product;
import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(String id, String sku, String name, Category category, BigDecimal currentPrice,
                              int stockLevel, int reorderThreshold, int demandVelocity, ProductStatus status,
                              boolean belowReorderThreshold, BigDecimal costPrice, BigDecimal marginFloor,
                              String supplierId, Instant updatedAt) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getSku(), p.getName(), p.getCategory(), p.getCurrentPrice(),
                p.getStockLevel(), p.getReorderThreshold(), p.getDemandVelocity(), p.getStatus(),
                p.isBelowReorderThreshold(), p.getCostPrice(), p.getMarginFloor(), p.getSupplierId(),
                p.getUpdatedAt());
    }
}
