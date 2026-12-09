package com.stockpulse.advisor.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockpulse.advisor.AdvisorContext;
import com.stockpulse.advisor.ReorderRecommendation;
import com.stockpulse.advisor.ReorderStrategy;
import com.stockpulse.llm.LlmGateway;
import org.springframework.stereotype.Component;

/** LLM reorder sizing. A separate call from pricing so each can fall back on its own. */
@Component
public class AiReorderStrategy implements ReorderStrategy {

    public static final String NAME = "ai";

    private final LlmGateway gateway;
    private final PromptFactory prompts;
    private final LlmJsonParser parser;

    public AiReorderStrategy(LlmGateway gateway, PromptFactory prompts, LlmJsonParser parser) {
        this.gateway = gateway;
        this.prompts = prompts;
        this.parser = parser;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public ReorderRecommendation recommendReorder(AdvisorContext context) {
        String raw = gateway.complete(PromptFactory.SYSTEM_PROMPT, prompts.reorderPrompt(context));
        JsonNode json = parser.parseObject(raw);
        return new ReorderRecommendation(
                parser.requireInt(json, "recommendedQuantity"),
                parser.optionalInt(json, "suggestedLeadTimeDays"),
                parser.requireDouble(json, "confidence"),
                parser.requireText(json, "reasoning"));
    }
}
