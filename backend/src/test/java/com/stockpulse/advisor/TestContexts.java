package com.stockpulse.advisor;

import com.stockpulse.common.Category;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.config.StockpulseProperties;
import java.math.BigDecimal;
import java.util.List;

public final class TestContexts {

    private TestContexts() {
    }

    public static StockpulseProperties props() {
        return new StockpulseProperties(
                new StockpulseProperties.Strategy("rule", "rule"),
                new StockpulseProperties.Signals(3.0),
                new StockpulseProperties.Guardrails(new BigDecimal("0.5"), new BigDecimal("1.5"), 10, 60, 7),
                List.of());
    }

    public static AdvisorContext context(String price, int stock, int threshold, int velocity, Double peerAvg) {
        return new AdvisorContext("PRD-1", "SKU-1", "Test", Category.APPAREL, new BigDecimal(price), stock, threshold,
                velocity, peerAvg, TriggerReason.INVENTORY_LOW, null, null);
    }
}
