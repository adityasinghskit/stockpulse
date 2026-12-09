package com.stockpulse.product;

import com.stockpulse.common.Category;
import com.stockpulse.common.ProductStatus;
import com.stockpulse.product.dto.CreateProductRequest;
import com.stockpulse.product.dto.InventorySnapshotResponse;
import com.stockpulse.product.dto.OrderRequest;
import com.stockpulse.product.dto.ProductResponse;
import com.stockpulse.product.dto.StockUpdateRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProductRequest req) {
        ProductResponse created = service.create(req);
        return ResponseEntity.created(URI.create("/products/" + created.id())).body(created);
    }

    @GetMapping
    public List<ProductResponse> list(@RequestParam(required = false) ProductStatus status,
                                      @RequestParam(required = false) Category category) {
        return service.list(status, category);
    }

    @GetMapping("/{id}")
    public ProductResponse get(@PathVariable String id) {
        return service.get(id);
    }

    /** Returns immediately; recommendation work runs asynchronously after commit. */
    @PatchMapping("/{id}/stock")
    public ProductResponse updateStock(@PathVariable String id, @Valid @RequestBody StockUpdateRequest req) {
        return service.updateStock(id, req.stockLevel());
    }

    /** Simulated sale. The body is optional and defaults to one unit. */
    @PostMapping("/{id}/orders")
    public ProductResponse order(@PathVariable String id, @Valid @RequestBody(required = false) OrderRequest req) {
        return service.recordOrder(id, req == null ? 1 : req.quantityOrDefault());
    }

    @GetMapping("/{id}/inventory-history")
    public List<InventorySnapshotResponse> history(@PathVariable String id) {
        return service.history(id);
    }
}
