import { STATUS_LABEL, TRIGGER_LABEL } from '../format.js';

export function TriggerBadge({ trigger }) {
  const auto = trigger === 'INVENTORY_LOW' || trigger === 'DEMAND_SPIKE';
  return (
    <span className={`badge trigger-${trigger.toLowerCase()}`} title={auto ? 'Raised automatically by the agentic loop' : undefined}>
      {auto && <span className="badge-dot" aria-hidden="true" />}
      {TRIGGER_LABEL[trigger] ?? trigger}
    </span>
  );
}

/** Which strategy produced the suggestion; flags rule fallbacks with the reason on hover. */
export function StrategyChip({ strategyName, fallbackReason }) {
  if (fallbackReason) {
    return (
      <span className="chip chip-fallback" title={fallbackReason}>
        Rule · fallback
      </span>
    );
  }
  return <span className={`chip chip-${strategyName}`}>{strategyName === 'ai' ? 'AI' : strategyName === 'rule' ? 'Rule' : strategyName}</span>;
}

export function StatusPill({ status }) {
  return <span className={`pill status-${status.toLowerCase()}`}>{STATUS_LABEL[status] ?? status}</span>;
}

export function ConfidenceMeter({ value }) {
  const pct = Math.round(value * 100);
  return (
    <span className="confidence" title={`Confidence ${pct}%`}>
      <span className="confidence-track">
        <span className="confidence-fill" style={{ width: `${pct}%` }} />
      </span>
      <span className="confidence-value">{pct}%</span>
    </span>
  );
}
