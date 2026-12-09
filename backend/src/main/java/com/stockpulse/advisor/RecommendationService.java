package com.stockpulse.advisor;

import com.stockpulse.advisor.rule.RulePricingStrategy;
import com.stockpulse.advisor.rule.RuleReorderStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The one entry point both callers use (HTTP on-demand endpoints and the async agent loop):
 * run the active strategy, validate its output, and on any failure fall back to the rule
 * strategy. It always returns advice; it never persists anything.
 */
@Service
public class RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);

    private final StrategyRegistry registry;
    private final RecommendationValidator validator;
    private final RulePricingStrategy rulePricing;
    private final RuleReorderStrategy ruleReorder;

    public RecommendationService(StrategyRegistry registry, RecommendationValidator validator,
                                 RulePricingStrategy rulePricing, RuleReorderStrategy ruleReorder) {
        this.registry = registry;
        this.validator = validator;
        this.rulePricing = rulePricing;
        this.ruleReorder = ruleReorder;
    }

    public PricingAdvice advisePricing(AdvisorContext context) {
        PricingStrategy primary = registry.activePricing();
        try {
            PricingRecommendation rec = validator.validatePricing(context, primary.recommendPricing(context));
            return new PricingAdvice(rec, primary.name(), null);
        } catch (RuntimeException e) {
            if (primary == rulePricing) throw e;
            String reason = describe(primary.name(), e);
            log.warn("Pricing for {} ({}) fell back to rule strategy: {}", context.productId(), context.trigger(), reason);
            log.debug("Pricing strategy failure detail", e);
            PricingRecommendation rec = validator.clampPricing(context, rulePricing.recommendPricing(context));
            return new PricingAdvice(rec, rulePricing.name(), reason);
        }
    }

    public ReorderAdvice adviseReorder(AdvisorContext context) {
        ReorderStrategy primary = registry.activeReorder();
        try {
            ReorderRecommendation rec = validator.validateReorder(context, primary.recommendReorder(context));
            return new ReorderAdvice(rec, primary.name(), null);
        } catch (RuntimeException e) {
            if (primary == ruleReorder) throw e;
            String reason = describe(primary.name(), e);
            log.warn("Reorder for {} ({}) fell back to rule strategy: {}", context.productId(), context.trigger(), reason);
            log.debug("Reorder strategy failure detail", e);
            ReorderRecommendation rec = validator.clampReorder(context, ruleReorder.recommendReorder(context));
            return new ReorderAdvice(rec, ruleReorder.name(), reason);
        }
    }

    private static String describe(String strategy, RuntimeException e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        String reason = strategy + ": " + message;
        return reason.length() > 500 ? reason.substring(0, 500) + "…" : reason;
    }
}
