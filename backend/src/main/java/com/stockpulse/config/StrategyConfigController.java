package com.stockpulse.config;

import com.stockpulse.advisor.StrategyRegistry;
import com.stockpulse.config.dto.StrategyConfigResponse;
import com.stockpulse.config.dto.StrategyUpdateRequest;
import com.stockpulse.llm.LlmGateway;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Runtime strategy switching: takes effect on the next recommendation, with no restart. */
@RestController
@RequestMapping("/config/strategy")
public class StrategyConfigController {

    private final StrategyRegistry registry;
    private final LlmGateway llm;

    public StrategyConfigController(StrategyRegistry registry, LlmGateway llm) {
        this.registry = registry;
        this.llm = llm;
    }

    @GetMapping
    public StrategyConfigResponse get() {
        return new StrategyConfigResponse(registry.activePricing().name(), registry.activeReorder().name(),
                registry.pricingNames(), registry.reorderNames(), llm.isConfigured());
    }

    @PutMapping
    public StrategyConfigResponse update(@Valid @RequestBody StrategyUpdateRequest update) {
        if (update.pricing() != null) registry.switchPricing(update.pricing());
        if (update.reorder() != null) registry.switchReorder(update.reorder());
        return get();
    }
}
