package com.stockpulse.agent;

import com.stockpulse.common.ChangeType;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.config.StockpulseProperties;
import com.stockpulse.product.Product;
import com.stockpulse.product.ProductChangedEvent;
import com.stockpulse.product.ProductRepository;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Observe step: decides which triggers a product change fires, from the committed state.
 * <ul>
 *   <li>INVENTORY_LOW (or INITIAL for a newly created product): stock below the reorder threshold</li>
 *   <li>DEMAND_SPIKE: velocity rose and is above spikeMultiplier x the category peer average</li>
 * </ul>
 * Both can fire for the same change; each gets its own pair of suggestions.
 */
@Component
public class SignalDetector {

    private final ProductRepository products;
    private final double spikeMultiplier;

    public SignalDetector(ProductRepository products, StockpulseProperties props) {
        this.products = products;
        this.spikeMultiplier = props.signals().spikeMultiplier();
    }

    @Transactional(readOnly = true)
    public Set<TriggerReason> detect(ProductChangedEvent event) {
        Set<TriggerReason> triggers = EnumSet.noneOf(TriggerReason.class);
        Product product = products.findById(event.productId()).orElse(null);
        if (product == null) return triggers;

        if (product.isBelowReorderThreshold()) {
            triggers.add(event.changeType() == ChangeType.CREATED ? TriggerReason.INITIAL : TriggerReason.INVENTORY_LOW);
        }
        if (event.velocityIncreased()) {
            Double peerAverage = products.averageVelocityOfPeers(product.getCategory(), product.getId());
            if (isSpike(product.getDemandVelocity(), peerAverage, spikeMultiplier)) {
                triggers.add(TriggerReason.DEMAND_SPIKE);
            }
        }
        return triggers;
    }

    /**
     * Spike when velocity exceeds multiplier x peer average. The average excludes the product
     * itself, otherwise a spiking product raises its own baseline. A floor of 1 order/24h keeps
     * a category of idle peers from turning every single sale into a spike. No peers, no spike.
     */
    static boolean isSpike(int velocity, Double peerAverage, double multiplier) {
        if (peerAverage == null) return false;
        return velocity > multiplier * Math.max(peerAverage, 1.0);
    }
}
