package com.stockpulse.product;

import com.stockpulse.common.ChangeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Append-only ledger row: one per stock change, with the reason for it. */
@Entity
@Table(name = "inventory_snapshots")
public class InventorySnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String productId;

    private int previousStock;
    private int newStock;
    private int delta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChangeType changeType;

    private Instant createdAt;

    protected InventorySnapshot() {
    }

    public static InventorySnapshot of(String productId, int previousStock, int newStock, ChangeType changeType) {
        InventorySnapshot s = new InventorySnapshot();
        s.productId = productId;
        s.previousStock = previousStock;
        s.newStock = newStock;
        s.delta = newStock - previousStock;
        s.changeType = changeType;
        s.createdAt = Instant.now();
        return s;
    }

    public Long getId() { return id; }
    public String getProductId() { return productId; }
    public int getPreviousStock() { return previousStock; }
    public int getNewStock() { return newStock; }
    public int getDelta() { return delta; }
    public ChangeType getChangeType() { return changeType; }
    public Instant getCreatedAt() { return createdAt; }
}
