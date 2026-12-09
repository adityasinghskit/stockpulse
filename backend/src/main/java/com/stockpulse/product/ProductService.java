package com.stockpulse.product;

import com.stockpulse.common.Category;
import com.stockpulse.common.ChangeType;
import com.stockpulse.common.ConflictException;
import com.stockpulse.common.NotFoundException;
import com.stockpulse.common.ProductStatus;
import com.stockpulse.product.dto.CreateProductRequest;
import com.stockpulse.product.dto.InventorySnapshotResponse;
import com.stockpulse.product.dto.ProductResponse;
import java.util.Comparator;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Product writes. Each stock change records a ledger row and publishes a
 * {@link ProductChangedEvent}; recommendation work happens after commit, off this thread.
 */
@Service
@Transactional
public class ProductService {

    private final ProductRepository products;
    private final InventorySnapshotRepository snapshots;
    private final PendingSuggestionLookup pendingSuggestions;
    private final ApplicationEventPublisher events;

    public ProductService(ProductRepository products, InventorySnapshotRepository snapshots,
                          PendingSuggestionLookup pendingSuggestions, ApplicationEventPublisher events) {
        this.products = products;
        this.snapshots = snapshots;
        this.pendingSuggestions = pendingSuggestions;
        this.events = events;
    }

    public ProductResponse create(CreateProductRequest req) {
        if (products.existsBySku(req.sku())) {
            throw new ConflictException("SKU already exists: " + req.sku());
        }
        String id = "PRD-%03d".formatted(products.nextIdValue());
        Product product = Product.create(id, req.sku(), req.name(), req.category(), req.currentPrice(),
                req.stockLevel(), req.reorderThreshold(), req.costPrice(), req.marginFloor(), req.supplierId());
        products.save(product);
        snapshots.save(InventorySnapshot.of(id, 0, product.getStockLevel(), ChangeType.CREATED));
        events.publishEvent(new ProductChangedEvent(id, ChangeType.CREATED, 0, product.getStockLevel(), 0, 0));
        return ProductResponse.from(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list(ProductStatus status, Category category) {
        return products.findAll().stream()
                .filter(p -> status == null || p.getStatus() == status)
                .filter(p -> category == null || p.getCategory() == category)
                .sorted(Comparator.comparing(Product::getId))
                .map(ProductResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse get(String id) {
        return ProductResponse.from(find(id));
    }

    public ProductResponse updateStock(String id, int newLevel) {
        Product product = find(id);
        int previous = product.getStockLevel();
        product.adjustStock(newLevel);
        afterStockChange(product, previous, product.getDemandVelocity(), ChangeType.ADJUSTMENT);
        return ProductResponse.from(product);
    }

    public ProductResponse recordOrder(String id, int quantity) {
        Product product = find(id);
        int previousStock = product.getStockLevel();
        int previousVelocity = product.getDemandVelocity();
        product.recordSale(quantity);
        afterStockChange(product, previousStock, previousVelocity, ChangeType.ORDER);
        return ProductResponse.from(product);
    }

    @Transactional(readOnly = true)
    public List<InventorySnapshotResponse> history(String id) {
        find(id);
        return snapshots.findTop50ByProductIdOrderByCreatedAtDesc(id).stream()
                .map(InventorySnapshotResponse::from)
                .toList();
    }

    /**
     * Shared tail of every stock change: ledger row, status, event. Also called when an
     * accepted reorder suggestion adds inbound stock, inside the caller's transaction.
     */
    public void afterStockChange(Product product, int previousStock, int previousVelocity, ChangeType type) {
        snapshots.save(InventorySnapshot.of(product.getId(), previousStock, product.getStockLevel(), type));
        product.refreshStatus(pendingSuggestions.hasPending(product.getId()));
        events.publishEvent(new ProductChangedEvent(product.getId(), type, previousStock, product.getStockLevel(),
                previousVelocity, product.getDemandVelocity()));
    }

    private Product find(String id) {
        return products.findById(id).orElseThrow(() -> new NotFoundException("Product not found: " + id));
    }
}
