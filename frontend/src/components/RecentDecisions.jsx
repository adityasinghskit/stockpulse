import { money, timeAgo } from '../format.js';
import { TriggerBadge } from './Badges.jsx';

/** The last few decided suggestions: what was accepted, rejected or superseded. */
export function RecentDecisions({ pricing, reorder }) {
  const decided = [
    ...pricing.filter((s) => s.status !== 'PENDING').map((s) => ({ ...s, kind: 'pricing' })),
    ...reorder.filter((s) => s.status !== 'PENDING').map((s) => ({ ...s, kind: 'reorder' })),
  ]
    .sort((a, b) => (a.decidedAt < b.decidedAt ? 1 : -1))
    .slice(0, 10);

  return (
    <section className="panel">
      <div className="panel-head">
        <h2>Recent decisions</h2>
      </div>
      {decided.length === 0 ? (
        <div className="empty">No decisions yet.</div>
      ) : (
        <ul className="decisions">
          {decided.map((s) => (
            <li key={`${s.kind}${s.id}`}>
              <span className={`pill decision-${s.status.toLowerCase()}`}>{s.status.toLowerCase()}</span>
              <span className="decision-what">
                <strong>{s.productName}</strong>{' '}
                {s.kind === 'pricing'
                  ? `${money(s.currentPrice)} → ${money(s.recommendedPrice)}`
                  : `+${s.recommendedQuantity} units`}
              </span>
              <TriggerBadge trigger={s.triggerReason} />
              <span className="muted small push-right">{timeAgo(s.decidedAt)}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
