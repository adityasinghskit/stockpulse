package com.stockpulse.advisor.ai;

import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.advisor.RecommendationValidator;
import com.stockpulse.config.StockpulseProperties;
import java.math.BigDecimal;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Builds a different prompt per trigger. Inventory-low and demand-spike are different
 * merchandising decisions, so each prompt frames its own question, decision options and
 * tradeoffs; only the fact sheet about the product is shared.
 */
@Component
public class PromptFactory {

    public static final String SYSTEM_PROMPT = """
            You are a senior e-commerce merchandising analyst for an online store that sells electronics, \
            apparel and home goods. You recommend prices and replenishment quantities; a human merchandiser \
            reviews every recommendation before anything goes live.
            Ground every statement in the numbers you are given and never invent data you were not given \
            (competitor prices, costs, seasonality). When the data is ambiguous, say so and lower your confidence.
            Respond with exactly one JSON object and nothing else: no markdown, no code fences, no commentary.""";

    private static final String PRICING_JSON = """
            Return JSON exactly in this shape:
            {"recommendedPrice": <number, 2 decimals>, "direction": "INCREASE" | "DECREASE" | "HOLD", \
            "confidence": <number 0.0-1.0>, "reasoning": "<2-4 sentences>"}""";

    private static final String REORDER_JSON = """
            Return JSON exactly in this shape:
            {"recommendedQuantity": <whole number>, "suggestedLeadTimeDays": <whole number>, \
            "confidence": <number 0.0-1.0>, "reasoning": "<2-4 sentences>"}""";

    private final RecommendationValidator validator;
    private final int defaultLeadTimeDays;
    private final int maxLeadTimeDays;
    private final double spikeMultiplier;

    public PromptFactory(RecommendationValidator validator, StockpulseProperties props) {
        this.validator = validator;
        this.defaultLeadTimeDays = props.guardrails().defaultLeadTimeDays();
        this.maxLeadTimeDays = props.guardrails().maxLeadTimeDays();
        this.spikeMultiplier = props.signals().spikeMultiplier();
    }

    public String pricingPrompt(AdvisorContext c) {
        return switch (c.trigger()) {
            case INVENTORY_LOW -> inventoryLowPricing(c);
            case DEMAND_SPIKE -> demandSpikePricing(c);
            case MANUAL, INITIAL -> generalPricing(c);
        };
    }

    public String reorderPrompt(AdvisorContext c) {
        return switch (c.trigger()) {
            case INVENTORY_LOW -> inventoryLowReorder(c);
            case DEMAND_SPIKE -> demandSpikeReorder(c);
            case MANUAL, INITIAL -> generalReorder(c);
        };
    }

    // ---------------------------------------------------------------- pricing

    private String inventoryLowPricing(AdvisorContext c) {
        return """
                SITUATION: INVENTORY LOW
                Stock has fallen below the reorder threshold. Replenishment is not confirmed yet; assume a \
                supplier lead time of about %d days. Decide what price the remaining units should sell at.

                %s

                DECISION
                Low stock is an ambiguous signal. Pick exactly one of these and justify it from the numbers:
                A. PROTECT: raise the price (typically 3-15%%) so the remaining units last until replenishment and \
                earn more margin. Fits when demand is at or above category peers and days of cover is shorter \
                than the lead time, because the item would otherwise sell out.
                B. CLEAR: lower the price (typically 5-20%%) to move the remaining units. Fits when demand is weak \
                relative to peers: the low stock is leftover inventory, not scarcity, and a price rise would stall \
                it further. Common for end-of-line apparel.
                C. HOLD: keep the current price. Fits when the signals conflict, when stock is zero (a price change \
                sells nothing until restock), or when days of cover comfortably exceeds the lead time.

                RULES
                - recommendedPrice must be between $%s and $%s. Stay within ±15%% of the current price unless you \
                state an exceptional reason.%s
                - If direction is HOLD, recommendedPrice equals the current price.
                - confidence reflects how clearly the data supports your option; conflicting signals mean 0.6 or less.
                - reasoning: start with the option name (PROTECT, CLEAR or HOLD), cite the numbers that decided it \
                (stock vs threshold, days of cover, velocity vs peers), and name what you are trading off \
                (e.g. margin vs conversion, stockout risk vs unsold stock).

                %s"""
                .formatted(defaultLeadTimeDays, facts(c), validator.minPrice(c), validator.maxPrice(c),
                        marginRule(c), PRICING_JSON);
    }

    private String demandSpikePricing(AdvisorContext c) {
        return """
                SITUATION: DEMAND SPIKE
                Demand velocity has jumped to %s the category peer average (the spike threshold is %.1fx). Decide \
                whether to capture the extra willingness to pay, and by how much, without killing the momentum.

                %s

                DECISION
                1. Judge whether the spike is likely SUSTAINED (steady, broad demand) or TRANSIENT (a viral moment \
                that fades within days). You only have 24h velocity, so state your assumption explicitly.
                2. Price accordingly:
                   - A modest increase (3-10%%) usually captures value from a spike without visible gouging or \
                stalled conversion. This is the default.
                   - A larger increase (10-15%%) only when stock is also scarce: if days of cover at the spike rate is \
                below the ~%d day lead time, the item sells out anyway, so a higher price rations the remaining units.
                   - HOLD when stock is deep and riding the momentum (reviews, ranking, new customers) is worth more \
                than the margin, or when the spike looks too fragile to price against.
                   - Do not discount during a spike.

                RULES
                - recommendedPrice must be between $%s and $%s and should stay within +15%% of the current price.%s
                - If direction is HOLD, recommendedPrice equals the current price.
                - confidence: a single 24h reading is thin evidence; do not exceed 0.8 unless stock scarcity also supports it.
                - reasoning: state your sustained-vs-transient assumption, cite the velocity multiple and stock / days \
                of cover, and name the tradeoff (captured margin vs momentum and customer goodwill, and stockout timing).

                %s"""
                .formatted(multiple(c), spikeMultiplier, facts(c), defaultLeadTimeDays,
                        validator.minPrice(c), validator.maxPrice(c), marginRule(c), PRICING_JSON);
    }

    private String generalPricing(AdvisorContext c) {
        String situation = c.trigger().name().equals("INITIAL")
                ? "INITIAL REVIEW: this product was flagged for price review when it entered the catalog or at system start."
                : "MANUAL REVIEW: a merchandiser asked for a price check on this product.";
        return """
                SITUATION: %s
                No single signal fired, so weigh stock position and demand together.

                %s

                DECISION
                - If stock is below the reorder threshold, weigh protecting scarce units (raise) against clearing a \
                slow mover (lower), based on demand vs peers.
                - If demand is well above peers with healthy stock, a modest increase may capture value.
                - If demand is well below peers with deep stock, a modest decrease may restore conversion.
                - Otherwise HOLD. Small, defensible moves beat large ones.

                RULES
                - recommendedPrice must be between $%s and $%s.%s
                - If direction is HOLD, recommendedPrice equals the current price.
                - reasoning: cite the numbers that drove the decision and the main tradeoff.

                %s"""
                .formatted(situation, facts(c), validator.minPrice(c), validator.maxPrice(c), marginRule(c), PRICING_JSON);
    }

    // ---------------------------------------------------------------- reorder

    private String inventoryLowReorder(AdvisorContext c) {
        return """
                SITUATION: INVENTORY LOW - REPLENISHMENT
                Stock is below the reorder threshold. Recommend how many units to order now.

                %s

                REFERENCE: the baseline policy orders (threshold x 3) - stock = %d units. Improve on it using demand.

                GUIDANCE
                - Demand during the lead time ≈ velocity (orders/24h) x lead time days. Order enough to cover it plus \
                safety stock (about 30-50%% of lead-time demand, and at least the reorder threshold), landing \
                comfortably above the threshold.
                - If demand is weak relative to peers, order less than the baseline to avoid dead stock.
                - If stock is zero, every day out of stock loses sales: suggest the shortest realistic lead time.

                RULES
                - recommendedQuantity: whole number between 1 and %d.
                - suggestedLeadTimeDays: whole number between 1 and %d (default assumption %d).
                - reasoning: show the arithmetic you used (velocity x lead time + safety stock - stock on hand) and \
                say why you went above or below the baseline.

                %s"""
                .formatted(facts(c), c.baselineReorderQuantity(), validator.maxReorderQuantity(c),
                        maxLeadTimeDays, defaultLeadTimeDays, REORDER_JSON);
    }

    private String demandSpikeReorder(AdvisorContext c) {
        return """
                SITUATION: DEMAND SPIKE - REPLENISHMENT
                Demand jumped to %s the category peer average. Size an order for demand that is likely to persist, \
                not for the peak.

                %s

                REFERENCE: the baseline policy orders (threshold x 3) - stock = %d units, which ignores the spike.

                GUIDANCE
                - Assume elevated demand decays back toward the category average over roughly 1-2 weeks unless the \
                numbers suggest otherwise. Ordering for peak velocity over a long horizon leaves excess stock when \
                the spike fades.
                - Cover the lead time at the elevated rate, plus a modest buffer; avoid a stockout during the spike, \
                which is when stockouts cost the most.
                - If stock is already below the reorder threshold, the order must also restore the threshold.

                RULES
                - recommendedQuantity: whole number between 1 and %d.
                - suggestedLeadTimeDays: whole number between 1 and %d (default assumption %d).
                - reasoning: state your decay assumption and the arithmetic, and say how the order compares to the baseline.

                %s"""
                .formatted(multiple(c), facts(c), c.baselineReorderQuantity(), validator.maxReorderQuantity(c),
                        maxLeadTimeDays, defaultLeadTimeDays, REORDER_JSON);
    }

    private String generalReorder(AdvisorContext c) {
        return """
                SITUATION: %s REPLENISHMENT REVIEW
                Recommend a reorder quantity for this product.

                %s

                REFERENCE: the baseline policy orders (threshold x 3) - stock = %d units.

                GUIDANCE
                - Cover lead-time demand (velocity x lead time) plus safety stock, ending above the reorder threshold.
                - If stock is already healthy, a small order is fine; never recommend 0 (minimum 1).

                RULES
                - recommendedQuantity: whole number between 1 and %d.
                - suggestedLeadTimeDays: whole number between 1 and %d (default assumption %d).
                - reasoning: show the arithmetic and compare to the baseline.

                %s"""
                .formatted(c.trigger().name(), facts(c), c.baselineReorderQuantity(), validator.maxReorderQuantity(c),
                        maxLeadTimeDays, defaultLeadTimeDays, REORDER_JSON);
    }

    // ---------------------------------------------------------------- shared fact sheet

    private String facts(AdvisorContext c) {
        int shortfall = c.reorderThreshold() - c.stockLevel();
        String stockLine = shortfall > 0
                ? "%d units vs reorder threshold %d (%d units below threshold)".formatted(c.stockLevel(), c.reorderThreshold(), shortfall)
                : "%d units vs reorder threshold %d (%d units above threshold)".formatted(c.stockLevel(), c.reorderThreshold(), -shortfall);
        String peers = c.peerAverageVelocity() == null
                ? "no other products in this category to compare against"
                : "category peers average %s orders/24h, so this product is at %s the peer average"
                    .formatted(fmt(c.peerAverageVelocity()), multiple(c));
        String cover = c.daysOfCover() == null
                ? "no recent demand, so stock is not depleting"
                : "%s days at the current rate".formatted(fmt(c.daysOfCover()));
        String cost = c.costPrice() == null
                ? "unknown (no cost data yet)"
                : "$%s%s".formatted(c.costPrice(), c.marginFloorPrice() == null ? ""
                    : ", minimum allowed price $%s".formatted(c.marginFloorPrice()));
        return """
                PRODUCT FACTS
                - Product: %s (SKU %s), category %s
                - Current price: $%s
                - Stock on hand: %s
                - Demand: %d orders in the last 24h; %s
                - Days of cover: %s
                - Unit cost: %s"""
                .formatted(c.productName(), c.sku(), c.category(), c.currentPrice(), stockLine,
                        c.demandVelocity(), peers, cover, cost);
    }

    private static String marginRule(AdvisorContext c) {
        BigDecimal floor = c.marginFloorPrice();
        return floor == null ? "" : "\n- Never go below the margin floor price of $" + floor + ".";
    }

    private static String multiple(AdvisorContext c) {
        Double m = c.velocityMultiple();
        return m == null ? "an unknown multiple of" : fmt(m) + "x";
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
