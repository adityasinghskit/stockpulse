import { money } from '../format.js';
import { StatusPill } from './Badges.jsx';
import { SuggestionCard } from './SuggestionCard.jsx';

/**
 * Pending suggestions grouped by product, newest activity first. Each group shows the
 * product's live stock and price so the reviewer sees what the suggestion would change.
 */
export function ReviewQueue({ products, pricing, reorder, newIds, busy, onDecide }) {
  const pendingPricing = pricing.filter((s) => s.status === 'PENDING');
  const pendingReorder = reorder.filter((s) => s.status === 'PENDING');

  const groups = new Map();
  const add = (kind, s) => {
    if (!groups.has(s.productId)) groups.set(s.productId, { pricing: [], reorder: [], latest: '' });
    const g = groups.get(s.productId);
    g[kind].push(s);
    if (s.createdAt > g.latest) g.latest = s.createdAt;
  };
  pendingPricing.forEach((s) => add('pricing', s));
  pendingReorder.forEach((s) => add('reorder', s));

  const productsById = Object.fromEntries(products.map((p) => [p.id, p]));
  const ordered = [...groups.entries()].sort((a, b) => (a[1].latest < b[1].latest ? 1 : -1));

  return (
    <section className="panel">
      <div className="panel-head">
        <h2>Review queue</h2>
        <span className="muted">
          {pendingPricing.length} pricing · {pendingReorder.length} reorder pending
        </span>
      </div>

      {ordered.length === 0 && (
        <div className="empty">
          Nothing to review. Sell a product below its reorder threshold in the catalog to trigger the agent.
        </div>
      )}

      <div className="queue">
        {ordered.map(([productId, g]) => {
          const p = productsById[productId];
          return (
            <div className="queue-group" key={productId}>
              <div className="queue-product">
                <div>
                  <strong>{p?.name ?? productId}</strong>
                  <span className="muted small"> {productId} · {p?.sku}</span>
                </div>
                {p && (
                  <div className="queue-product-stats">
                    <span>{money(p.currentPrice)}</span>
                    <span className={p.belowReorderThreshold ? 'text-warn' : ''}>
                      stock {p.stockLevel}/{p.reorderThreshold}
                    </span>
                    <span>{p.demandVelocity} orders/24h</span>
                    <StatusPill status={p.status} />
                  </div>
                )}
              </div>
              <div className="queue-cards">
                {g.pricing.map((s) => (
                  <SuggestionCard key={`p${s.id}`} kind="pricing" suggestion={s} isNew={newIds.has(`p${s.id}`)}
                                  busy={busy[`pricing-${s.id}`]} onDecide={onDecide} />
                ))}
                {g.reorder.map((s) => (
                  <SuggestionCard key={`r${s.id}`} kind="reorder" suggestion={s} isNew={newIds.has(`r${s.id}`)}
                                  busy={busy[`reorder-${s.id}`]} onDecide={onDecide} />
                ))}
              </div>
            </div>
          );
        })}
      </div>
    </section>
  );
}
