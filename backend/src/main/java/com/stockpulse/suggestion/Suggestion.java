package com.stockpulse.suggestion;

import com.stockpulse.common.ConflictException;
import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import com.stockpulse.product.Product;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;

/**
 * State shared by pricing and reorder suggestions, including the review state machine:
 * PENDING → ACCEPTED | REJECTED | SUPERSEDED. Only PENDING suggestions can change.
 */
@MappedSuperclass
public abstract class Suggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    private double confidence;

    @Column(nullable = false, columnDefinition = "text")
    private String reasoning;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SuggestionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TriggerReason triggerReason;

    /** Strategy that produced the recommendation ("ai", "rule", ...). */
    @Column(nullable = false)
    private String strategyName;

    /** Why the active strategy was replaced by the rule fallback; null when it was not. */
    @Column(columnDefinition = "text")
    private String fallbackReason;

    private Instant createdAt;
    private Instant decidedAt;

    protected Suggestion() {
    }

    protected Suggestion(Product product, double confidence, String reasoning, TriggerReason triggerReason,
                         String strategyName, String fallbackReason) {
        this.product = product;
        this.confidence = confidence;
        this.reasoning = reasoning;
        this.triggerReason = triggerReason;
        this.strategyName = strategyName;
        this.fallbackReason = fallbackReason;
        this.status = SuggestionStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public void accept() {
        transitionTo(SuggestionStatus.ACCEPTED);
    }

    public void reject() {
        transitionTo(SuggestionStatus.REJECTED);
    }

    /** Closed because a sibling suggestion was accepted and made this one stale. */
    public void supersede() {
        transitionTo(SuggestionStatus.SUPERSEDED);
    }

    public boolean isPending() {
        return status == SuggestionStatus.PENDING;
    }

    private void transitionTo(SuggestionStatus target) {
        if (!isPending()) {
            throw new ConflictException("Suggestion %d is already %s".formatted(id, status));
        }
        status = target;
        decidedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public double getConfidence() { return confidence; }
    public String getReasoning() { return reasoning; }
    public SuggestionStatus getStatus() { return status; }
    public TriggerReason getTriggerReason() { return triggerReason; }
    public String getStrategyName() { return strategyName; }
    public String getFallbackReason() { return fallbackReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
