package com.stockpulse.suggestion.dto;

import com.stockpulse.common.SuggestionStatus;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /pricing-suggestions/{id} and /reorder-suggestions/{id}: ACCEPTED or REJECTED. */
public record DecisionRequest(@NotNull SuggestionStatus status) {
}
