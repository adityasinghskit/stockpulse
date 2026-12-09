import { useCallback, useState } from 'react';
import { api } from './api.js';
import { useConsoleData } from './useConsoleData.js';
import { Header } from './components/Header.jsx';
import { ReviewQueue } from './components/ReviewQueue.jsx';
import { Catalog } from './components/Catalog.jsx';
import { RecentDecisions } from './components/RecentDecisions.jsx';

export default function App() {
  const { products, pricing, reorder, strategy, loading, error, lastUpdated, newIds, refresh } = useConsoleData();
  const [busy, setBusy] = useState({});
  const [toast, setToast] = useState(null);

  const notify = useCallback((kind, text) => {
    setToast({ kind, text });
    setTimeout(() => setToast(null), kind === 'error' ? 6000 : 3000);
  }, []);

  /** Runs one user action with a per-button busy flag, then refreshes so the result shows at once. */
  const run = useCallback(
    async (key, fn, successText, busyValue = true) => {
      setBusy((b) => ({ ...b, [key]: busyValue }));
      try {
        await fn();
        if (successText) notify('ok', successText);
        await refresh();
      } catch (e) {
        notify('error', e.message);
        throw e;
      } finally {
        setBusy((b) => {
          const next = { ...b };
          delete next[key];
          return next;
        });
      }
    },
    [notify, refresh]
  );

  const onCatalogAction = useCallback((key, fn) => run(key, fn).catch(() => {}), [run]);

  const onDecide = useCallback(
    (kind, id, status) => {
      const call = kind === 'pricing' ? api.decidePricing : api.decideReorder;
      const text =
        status === 'REJECTED' ? 'Suggestion rejected'
          : kind === 'pricing' ? 'Price updated' : 'Inbound stock received';
      run(`${kind}-${id}`, () => call(id, status), text, status).catch(() => {});
    },
    [run]
  );

  const onStrategyChange = useCallback(
    (which, value) =>
      run(`strategy-${which}`, () => api.setStrategy({ [which]: value }),
        `${which === 'pricing' ? 'Pricing' : 'Reorder'} strategy set to ${value}`).catch(() => {}),
    [run]
  );

  return (
    <div className="app">
      <Header strategy={strategy} lastUpdated={lastUpdated} error={error} busy={busy}
              onStrategyChange={onStrategyChange} />

      {error && (
        <div className="banner banner-error" role="alert">
          {error} <button className="btn btn-sm" onClick={refresh}>Retry</button>
        </div>
      )}

      {loading ? (
        <div className="loading">Loading catalog…</div>
      ) : (
        <main className="layout">
          <div className="col-main">
            <ReviewQueue products={products} pricing={pricing} reorder={reorder} newIds={newIds}
                         busy={busy} onDecide={onDecide} />
            <Catalog products={products} busy={busy} onAction={onCatalogAction} />
          </div>
          <aside className="col-side">
            <RecentDecisions pricing={pricing} reorder={reorder} />
            <section className="panel help">
              <h2>Demo path</h2>
              <ol>
                <li><strong>Sell 1</strong> on a product near its threshold (PRD-003, PRD-008).</li>
                <li>Within a few seconds the agent queues pricing and reorder suggestions, badged by trigger.</li>
                <li>Read the reasoning, then <strong>Accept</strong>: the price or stock updates live.</li>
              </ol>
              <p className="muted small">Keep selling PRD-008 (8 orders from the clean seed) to cross the demand-spike threshold.</p>
            </section>
          </aside>
        </main>
      )}

      {toast && <div className={`toast toast-${toast.kind}`} role="status">{toast.text}</div>}
    </div>
  );
}
