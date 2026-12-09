package com.stockpulse.product.dto;

import com.stockpulse.common.ChangeType;
import com.stockpulse.product.InventorySnapshot;
import java.time.Instant;

public record InventorySnapshotResponse(Long id, int previousStock, int newStock, int delta, ChangeType changeType,
                                        Instant createdAt) {

    public static InventorySnapshotResponse from(InventorySnapshot s) {
        return new InventorySnapshotResponse(s.getId(), s.getPreviousStock(), s.getNewStock(), s.getDelta(),
                s.getChangeType(), s.getCreatedAt());
    }
}
