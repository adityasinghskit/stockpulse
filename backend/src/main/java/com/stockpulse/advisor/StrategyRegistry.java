package com.stockpulse.advisor;

import com.stockpulse.config.StockpulseProperties;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Holds every registered strategy by name and which one is active. Switching is an atomic
 * reference swap, so it takes effect on the next recommendation from any thread, with no restart.
 * A new strategy bean shows up here automatically.
 */
@Component
public class StrategyRegistry {

    private final Map<String, PricingStrategy> pricing;
    private final Map<String, ReorderStrategy> reorder;
    private final AtomicReference<PricingStrategy> activePricing = new AtomicReference<>();
    private final AtomicReference<ReorderStrategy> activeReorder = new AtomicReference<>();

    public StrategyRegistry(List<PricingStrategy> pricingStrategies, List<ReorderStrategy> reorderStrategies,
                            StockpulseProperties props) {
        this.pricing = pricingStrategies.stream().collect(Collectors.toUnmodifiableMap(PricingStrategy::name, Function.identity()));
        this.reorder = reorderStrategies.stream().collect(Collectors.toUnmodifiableMap(ReorderStrategy::name, Function.identity()));
        switchPricing(props.strategy().pricing());
        switchReorder(props.strategy().reorder());
    }

    public PricingStrategy activePricing() {
        return activePricing.get();
    }

    public ReorderStrategy activeReorder() {
        return activeReorder.get();
    }

    public void switchPricing(String name) {
        activePricing.set(lookup(pricing, name, "pricing"));
    }

    public void switchReorder(String name) {
        activeReorder.set(lookup(reorder, name, "reorder"));
    }

    public Set<String> pricingNames() {
        return new TreeSet<>(pricing.keySet());
    }

    public Set<String> reorderNames() {
        return new TreeSet<>(reorder.keySet());
    }

    private static <T> T lookup(Map<String, T> strategies, String name, String kind) {
        T strategy = name == null ? null : strategies.get(name.trim().toLowerCase());
        if (strategy == null) {
            throw new IllegalArgumentException("Unknown %s strategy '%s'. Available: %s"
                    .formatted(kind, name, new TreeSet<>(strategies.keySet())));
        }
        return strategy;
    }
}
