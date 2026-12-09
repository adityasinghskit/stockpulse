package com.stockpulse.suggestion;

import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.common.NotFoundException;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.Product;
import com.stockpulse.product.ProductRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Reads a product and its category baseline into an immutable {@link AdvisorContext}. */
@Component
public class AdvisorContextFactory {

    private final ProductRepository products;

    public AdvisorContextFactory(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public AdvisorContext build(String productId, TriggerReason trigger) {
        Product p = products.findById(productId)
                .orElseThrow(() -> new NotFoundException("Product not found: " + productId));
        Double peerAverage = products.averageVelocityOfPeers(p.getCategory(), p.getId());
        return new AdvisorContext(p.getId(), p.getSku(), p.getName(), p.getCategory(), p.getCurrentPrice(),
                p.getStockLevel(), p.getReorderThreshold(), p.getDemandVelocity(), peerAverage, trigger,
                p.getCostPrice(), p.getMarginFloor());
    }
}
