package com.stockpulse.config;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("stockpulse")
public record StockpulseProperties(Strategy strategy, Signals signals, Guardrails guardrails, List<String> corsOrigins) {

    /** Initial active strategy names; changed at runtime through /config/strategy. */
    public record Strategy(String pricing, String reorder) {}

    public record Signals(double spikeMultiplier) {}

    /** Deterministic bounds every strategy's output must satisfy. */
    public record Guardrails(BigDecimal minPriceRatio,
                             BigDecimal maxPriceRatio,
                             int maxReorderMultiplier,
                             int maxLeadTimeDays,
                             int defaultLeadTimeDays) {}
}
