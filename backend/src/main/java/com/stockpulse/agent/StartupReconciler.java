package com.stockpulse.agent;

import com.stockpulse.common.ProductStatus;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.PendingSuggestionLookup;
import com.stockpulse.product.Product;
import com.stockpulse.product.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A product marked PRICE_REVIEW_PENDING with nothing to review (e.g. seeded PRD-003) is an
 * inconsistent state. At startup, queue INITIAL suggestions for such products so the
 * merchandiser has something to act on.
 */
@Component
public class StartupReconciler {

    private static final Logger log = LoggerFactory.getLogger(StartupReconciler.class);

    private final ProductRepository products;
    private final PendingSuggestionLookup pending;
    private final RecommendationAgent agent;

    public StartupReconciler(ProductRepository products, PendingSuggestionLookup pending, RecommendationAgent agent) {
        this.products = products;
        this.pending = pending;
        this.agent = agent;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void reconcile() {
        for (Product product : products.findByStatus(ProductStatus.PRICE_REVIEW_PENDING)) {
            if (!pending.hasPending(product.getId())) {
                log.info("{} is flagged for review with nothing queued; generating INITIAL suggestions", product.getId());
                agent.triggerAsync(product.getId(), TriggerReason.INITIAL);
            }
        }
    }
}
