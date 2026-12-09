package com.stockpulse.suggestion;

import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.suggestion.dto.DecisionRequest;
import com.stockpulse.suggestion.dto.PricingSuggestionResponse;
import com.stockpulse.suggestion.dto.ReorderSuggestionResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SuggestionController {

    private final SuggestionGenerationService generation;
    private final SuggestionDecisionService decisions;
    private final SuggestionQueryService queries;

    public SuggestionController(SuggestionGenerationService generation, SuggestionDecisionService decisions,
                                SuggestionQueryService queries) {
        this.generation = generation;
        this.decisions = decisions;
        this.queries = queries;
    }

    // ---- on-demand (MANUAL) suggestions: synchronous, same contract as the async loop

    @PostMapping("/products/{id}/suggest-pricing")
    @ResponseStatus(HttpStatus.CREATED)
    public PricingSuggestionResponse suggestPricing(@PathVariable String id) {
        return generation.generatePricing(id, TriggerReason.MANUAL)
                .map(PricingSuggestionResponse::from)
                .orElseThrow(() -> new IllegalStateException("Manual pricing suggestion was not created"));
    }

    @PostMapping("/products/{id}/suggest-reorder")
    @ResponseStatus(HttpStatus.CREATED)
    public ReorderSuggestionResponse suggestReorder(@PathVariable String id) {
        return generation.generateReorder(id, TriggerReason.MANUAL)
                .map(ReorderSuggestionResponse::from)
                .orElseThrow(() -> new IllegalStateException("Manual reorder suggestion was not created"));
    }

    // ---- review queue

    @GetMapping("/pricing-suggestions")
    public List<PricingSuggestionResponse> pricingSuggestions(@RequestParam(required = false) SuggestionStatus status,
                                                              @RequestParam(required = false) String productId) {
        return queries.pricing(status, productId);
    }

    @GetMapping("/reorder-suggestions")
    public List<ReorderSuggestionResponse> reorderSuggestions(@RequestParam(required = false) SuggestionStatus status,
                                                              @RequestParam(required = false) String productId) {
        return queries.reorder(status, productId);
    }

    // ---- human checkpoint: the only place prices and stock change on a suggestion's behalf

    @PatchMapping("/pricing-suggestions/{id}")
    public PricingSuggestionResponse decidePricing(@PathVariable Long id, @Valid @RequestBody DecisionRequest req) {
        return PricingSuggestionResponse.from(decisions.decidePricing(id, req.status()));
    }

    @PatchMapping("/reorder-suggestions/{id}")
    public ReorderSuggestionResponse decideReorder(@PathVariable Long id, @Valid @RequestBody DecisionRequest req) {
        return ReorderSuggestionResponse.from(decisions.decideReorder(id, req.status()));
    }
}
