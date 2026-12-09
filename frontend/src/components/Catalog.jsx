import { useState } from 'react';
import { api } from '../api.js';
import { money } from '../format.js';
import { StatusPill } from './Badges.jsx';

const CATEGORIES = ['ALL', 'ELECTRONICS', 'APPAREL', 'HOME'];

/** Product list with the demo controls: simulate a sale, set stock, request suggestions on demand. */
export function Catalog({ products, busy, onAction }) {
  const [category, setCategory] = useState('ALL');
  const [lowOnly, setLowOnly] = useState(false);

  const visible = products
    .filter((p) => category === 'ALL' || p.category === category)
    .filter((p) => !lowOnly || p.belowReorderThreshold);

  return (
    <section className="panel">
      <div className="panel-head">
        <h2>Catalog</h2>
        <div className="filters">
          {CATEGORIES.map((c) => (
            <button key={c} className={`seg ${category === c ? 'seg-on' : ''}`} onClick={() => setCategory(c)}>
              {c === 'ALL' ? 'All' : c.charAt(0) + c.slice(1).toLowerCase()}
            </button>
          ))}
          <label className="check">
            <input type="checkbox" checked={lowOnly} onChange={(e) => setLowOnly(e.target.checked)} />
            Below threshold
          </label>
        </div>
      </div>

      <div className="table-wrap">
        <table className="catalog">
          <thead>
            <tr>
              <th>Product</th>
              <th className="num">Price</th>
              <th>Stock vs threshold</th>
              <th className="num">Orders/24h</th>
              <th>Status</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {visible.map((p) => (
              <CatalogRow key={p.id} product={p} busy={busy} onAction={onAction} />
            ))}
            {visible.length === 0 && (
              <tr>
                <td colSpan={6} className="empty">No products match the filter.</td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function CatalogRow({ product: p, busy, onAction }) {
  const [stockInput, setStockInput] = useState('');
  const key = (action) => `${action}-${p.id}`;
  const scale = Math.max(p.reorderThreshold * 3, p.stockLevel, 1);
  const stockPct = Math.min(100, (p.stockLevel / scale) * 100);
  const thresholdPct = Math.min(100, (p.reorderThreshold / scale) * 100);

  const submitStock = (e) => {
    e.preventDefault();
    const level = Number(stockInput);
    if (stockInput === '' || !Number.isInteger(level) || level < 0) return;
    onAction(key('stock'), () => api.setStock(p.id, level)).then(() => setStockInput(''));
  };

  return (
    <tr>
      <td>
        <div className="product-name">{p.name}</div>
        <div className="muted small">{p.id} · {p.sku} · {p.category.toLowerCase()}</div>
      </td>
      <td className="num">{money(p.currentPrice)}</td>
      <td>
        <div className="stock-cell">
          <span className={`stock-num ${p.belowReorderThreshold ? 'text-warn' : ''}`}>
            {p.stockLevel}<span className="muted"> / {p.reorderThreshold}</span>
          </span>
          <span className="stock-bar" title={`Stock ${p.stockLevel}, reorder threshold ${p.reorderThreshold}`}>
            <span className={`stock-fill ${p.belowReorderThreshold ? 'low' : ''}`} style={{ width: `${stockPct}%` }} />
            <span className="stock-threshold" style={{ left: `${thresholdPct}%` }} />
          </span>
        </div>
      </td>
      <td className="num">{p.demandVelocity}</td>
      <td><StatusPill status={p.status} /></td>
      <td>
        <div className="actions">
          <button className="btn btn-primary btn-sm" disabled={p.stockLevel === 0 || !!busy[key('order')]}
                  onClick={() => onAction(key('order'), () => api.order(p.id, 1))}
                  title={p.stockLevel === 0 ? 'Out of stock' : 'Simulate one order of one unit'}>
            {busy[key('order')] ? 'Selling…' : 'Sell 1'}
          </button>
          <form className="stock-form" onSubmit={submitStock}>
            <input type="number" min="0" step="1" placeholder="stock" value={stockInput}
                   onChange={(e) => setStockInput(e.target.value)} aria-label={`Set stock for ${p.name}`} />
            <button className="btn btn-sm" disabled={stockInput === '' || !!busy[key('stock')]}>Set</button>
          </form>
          <button className="btn btn-sm" disabled={!!busy[key('suggest-pricing')]}
                  onClick={() => onAction(key('suggest-pricing'), () => api.suggestPricing(p.id))}>
            {busy[key('suggest-pricing')] ? 'Thinking…' : 'Suggest price'}
          </button>
          <button className="btn btn-sm" disabled={!!busy[key('suggest-reorder')]}
                  onClick={() => onAction(key('suggest-reorder'), () => api.suggestReorder(p.id))}>
            {busy[key('suggest-reorder')] ? 'Thinking…' : 'Suggest reorder'}
          </button>
        </div>
      </td>
    </tr>
  );
}
