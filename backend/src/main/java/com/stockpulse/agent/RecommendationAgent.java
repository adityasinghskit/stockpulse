package com.stockpulse.agent;

import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.ProductChangedEvent;
import com.stockpulse.suggestion.SuggestionGenerationService;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The agentic loop: observe (product change) → reason (strategy + fallback) → act (queue
 * PENDING suggestions) → checkpoint (a merchandiser accepts or rejects; nothing is applied here).
 *
 * <p>Runs AFTER_COMMIT, so it reads the committed stock and never acts on a rolled-back order,
 * and @Async, so the stock/order endpoint has already returned.
 */
@Component
public class RecommendationAgent {

    private static final Logger log = LoggerFactory.getLogger(RecommendationAgent.class);

    private final SignalDetector detector;
    private final SuggestionGenerationService generation;

    public RecommendationAgent(SignalDetector detector, SuggestionGenerationService generation) {
        this.detector = detector;
        this.generation = generation;
    }

    @Async(AsyncConfig.AGENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProductChanged(ProductChangedEvent event) {
        Set<TriggerReason> triggers = detector.detect(event);
        if (triggers.isEmpty()) return;
        log.info("{} {} (stock {} -> {}, velocity {} -> {}) fired {}", event.productId(), event.changeType(),
                event.previousStock(), event.newStock(), event.previousVelocity(), event.newVelocity(), triggers);
        triggers.forEach(trigger -> runTrigger(event.productId(), trigger));
    }

    /** Entry point for triggers that do not come from a product change (startup reconciliation). */
    @Async(AsyncConfig.AGENT_EXECUTOR)
    public void triggerAsync(String productId, TriggerReason trigger) {
        runTrigger(productId, trigger);
    }

    /** Both suggestion types per trigger, isolated so a failure in one never loses the other. */
    private void runTrigger(String productId, TriggerReason trigger) {
        try {
            generation.generatePricing(productId, trigger);
        } catch (RuntimeException e) {
            log.error("Pricing suggestion for {} ({}) failed", productId, trigger, e);
        }
        try {
            generation.generateReorder(productId, trigger);
        } catch (RuntimeException e) {
            log.error("Reorder suggestion for {} ({}) failed", productId, trigger, e);
        }
    }
}
