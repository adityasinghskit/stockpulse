import { money, pctChange, timeAgo } from '../format.js';
import { ConfidenceMeter, StrategyChip, TriggerBadge } from './Badges.jsx';

/** One pending pricing or reorder suggestion with its reasoning and the accept/reject checkpoint. */
export function SuggestionCard({ kind, suggestion: s, isNew, busy, onDecide }) {
  const isPricing = kind === 'pricing';

  return (
    <article className={`suggestion ${isNew ? 'is-new' : ''}`}>
      <header className="suggestion-head">
        <span className="suggestion-kind">{isPricing ? 'Price' : 'Reorder'}</span>
        <TriggerBadge trigger={s.triggerReason} />
        <StrategyChip strategyName={s.strategyName} fallbackReason={s.fallbackReason} />
        <span className="muted small push-right">{timeAgo(s.createdAt)}</span>
      </header>

      <div className="suggestion-body">
        {isPricing ? (
          <div className="headline">
            <span className="muted">{money(s.currentPrice)}</span>
            <span className="arrow" aria-hidden="true">→</span>
            <strong>{money(s.recommendedPrice)}</strong>
            <span className={`delta delta-${s.direction.toLowerCase()}`}>
              {s.direction === 'HOLD' ? 'Hold' : pctChange(s.currentPrice, s.recommendedPrice)}
            </span>
          </div>
        ) : (
          <div className="headline">
            <strong>+{s.recommendedQuantity} units</strong>
            <span className="muted">from {s.currentStock} in stock · {s.leadTimeDays}-day lead time</span>
          </div>
        )}
        <ConfidenceMeter value={s.confidence} />
      </div>

      <p className="reasoning">{s.reasoning}</p>
      {s.fallbackReason && <p className="fallback-note">AI unavailable: {s.fallbackReason}</p>}

      <footer className="suggestion-actions">
        <button className="btn btn-primary" disabled={busy} onClick={() => onDecide(kind, s.id, 'ACCEPTED')}>
          {busy === 'ACCEPTED' ? 'Accepting…' : isPricing ? 'Accept price' : 'Accept reorder'}
        </button>
        <button className="btn btn-ghost" disabled={busy} onClick={() => onDecide(kind, s.id, 'REJECTED')}>
          {busy === 'REJECTED' ? 'Rejecting…' : 'Reject'}
        </button>
      </footer>
    </article>
  );
}
