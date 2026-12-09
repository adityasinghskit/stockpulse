package com.stockpulse.product;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventorySnapshotRepository extends JpaRepository<InventorySnapshot, Long> {

    List<InventorySnapshot> findTop50ByProductIdOrderByCreatedAtDesc(String productId);
}
