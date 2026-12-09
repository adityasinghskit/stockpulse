package com.stockpulse.product;

import com.stockpulse.common.Category;
import com.stockpulse.common.ConflictException;
import com.stockpulse.common.ProductStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * A sellable SKU. Owns its own invariants: stock never goes negative, and status is
 * always derived from stock and pending-review state rather than set by callers.
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    private String id;

    @Column(nullable = false, unique = true)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal currentPrice;

    private int stockLevel;
    private int reorderThreshold;

    /** Orders in the last 24h. Kept as a counter; time-window decay is a deliberate exclusion. */
    private int demandVelocity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductStatus status;

    // --- Sprint 2 seams: nullable until margin guardrails and supplier catalog land ---
    @Column(precision = 10, scale = 2)
    private BigDecimal costPrice;

    /** Minimum margin over cost, as a fraction (0.20 = 20%). */
    @Column(precision = 5, scale = 4)
    private BigDecimal marginFloor;

    private String supplierId;

    @Version
    private long version;

    private Instant createdAt;
    private Instant updatedAt;

    protected Product() {
    }

    public static Product create(String id, String sku, String name, Category category, BigDecimal price,
                                 int stockLevel, int reorderThreshold,
                                 BigDecimal costPrice, BigDecimal marginFloor, String supplierId) {
        Product p = new Product();
        p.id = id;
        p.sku = sku;
        p.name = name;
        p.category = category;
        p.currentPrice = price;
        p.stockLevel = stockLevel;
        p.reorderThreshold = reorderThreshold;
        p.demandVelocity = 0;
        p.costPrice = costPrice;
        p.marginFloor = marginFloor;
        p.supplierId = supplierId;
        p.createdAt = Instant.now();
        p.updatedAt = p.createdAt;
        p.refreshStatus(false);
        return p;
    }

    /** A simulated sale: one order of {@code quantity} units. */
    public void recordSale(int quantity) {
        if (quantity < 1) throw new IllegalArgumentException("Order quantity must be at least 1");
        if (quantity > stockLevel) {
            throw new ConflictException("Cannot sell %d units of %s: only %d in stock".formatted(quantity, id, stockLevel));
        }
        stockLevel -= quantity;
        demandVelocity += 1;
    }

    public void adjustStock(int newLevel) {
        if (newLevel < 0) throw new IllegalArgumentException("Stock level cannot be negative");
        stockLevel = newLevel;
    }

    /** Simulated inbound shipment from an accepted reorder suggestion. */
    public void receiveInbound(int quantity) {
        if (quantity < 1) throw new IllegalArgumentException("Inbound quantity must be at least 1");
        stockLevel += quantity;
    }

    public void applyPrice(BigDecimal newPrice) {
        if (newPrice == null || newPrice.signum() <= 0) throw new IllegalArgumentException("Price must be positive");
        currentPrice = newPrice;
    }

    public void refreshStatus(boolean hasPendingSuggestions) {
        status = ProductStatus.derive(stockLevel, hasPendingSuggestions);
    }

    public boolean isBelowReorderThreshold() {
        return stockLevel < reorderThreshold;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public Category getCategory() { return category; }
    public BigDecimal getCurrentPrice() { return currentPrice; }
    public int getStockLevel() { return stockLevel; }
    public int getReorderThreshold() { return reorderThreshold; }
    public int getDemandVelocity() { return demandVelocity; }
    public ProductStatus getStatus() { return status; }
    public BigDecimal getCostPrice() { return costPrice; }
    public BigDecimal getMarginFloor() { return marginFloor; }
    public String getSupplierId() { return supplierId; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
