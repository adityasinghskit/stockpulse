package com.stockpulse.advisor.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.advisor.PricingRecommendation;
import com.stockpulse.advisor.PricingStrategy;
import com.stockpulse.common.PriceDirection;
import com.stockpulse.llm.LlmGateway;
import org.springframework.stereotype.Component;

/** LLM pricing: trigger-specific prompt → JSON → recommendation. Validation happens in RecommendationService. */
@Component
public class AiPricingStrategy implements PricingStrategy {

    public static final String NAME = "ai";

    private final LlmGateway gateway;
    private final PromptFactory prompts;
    private final LlmJsonParser parser;

    public AiPricingStrategy(LlmGateway gateway, PromptFactory prompts, LlmJsonParser parser) {
        this.gateway = gateway;
        this.prompts = prompts;
        this.parser = parser;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public PricingRecommendation recommendPricing(AdvisorContext context) {
        String raw = gateway.complete(PromptFactory.SYSTEM_PROMPT, prompts.pricingPrompt(context));
        JsonNode json = parser.parseObject(raw);
        return new PricingRecommendation(
                parser.requireDecimal(json, "recommendedPrice"),
                parser.optionalEnum(json, "direction", PriceDirection.class),
                parser.requireDouble(json, "confidence"),
                parser.requireText(json, "reasoning"));
    }
}
