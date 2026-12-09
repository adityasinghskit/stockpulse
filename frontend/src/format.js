export const money = (value) =>
  value == null ? '—' : `$${Number(value).toFixed(2)}`;

export const pctChange = (from, to) => {
  const a = Number(from);
  const b = Number(to);
  if (!a) return '';
  const pct = ((b - a) / a) * 100;
  return `${pct > 0 ? '+' : ''}${pct.toFixed(1)}%`;
};

export const timeAgo = (iso) => {
  if (!iso) return '';
  const seconds = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
  if (seconds < 60) return `${seconds}s ago`;
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) return `${minutes}m ago`;
  return `${Math.round(minutes / 60)}h ago`;
};

export const TRIGGER_LABEL = {
  INVENTORY_LOW: 'Inventory low',
  DEMAND_SPIKE: 'Demand spike',
  MANUAL: 'Manual',
  INITIAL: 'Initial review',
};

export const STATUS_LABEL = {
  ACTIVE: 'Active',
  PRICE_REVIEW_PENDING: 'Review pending',
  OUT_OF_STOCK: 'Out of stock',
};
