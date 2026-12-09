/** Title bar with the runtime strategy switch and live connection status. */
export function Header({ strategy, lastUpdated, error, busy, onStrategyChange }) {
  return (
    <header className="topbar">
      <div className="brand">
        <span className="brand-mark" aria-hidden="true">◆</span>
        <div>
          <h1>StockPulse</h1>
          <div className="muted small">Merchandising console</div>
        </div>
      </div>

      {strategy && (
        <div className="strategy">
          <StrategySelect label="Pricing" value={strategy.pricing} options={strategy.availablePricing}
                          disabled={!!busy['strategy-pricing']} onChange={(v) => onStrategyChange('pricing', v)} />
          <StrategySelect label="Reorder" value={strategy.reorder} options={strategy.availableReorder}
                          disabled={!!busy['strategy-reorder']} onChange={(v) => onStrategyChange('reorder', v)} />
          <span className={`llm ${strategy.llmConfigured ? 'llm-on' : 'llm-off'}`}
                title={strategy.llmConfigured ? 'LLM gateway configured' : 'LLM not configured: AI strategies fall back to rules'}>
            LLM {strategy.llmConfigured ? 'connected' : 'not configured'}
          </span>
        </div>
      )}

      <div className={`live ${error ? 'live-down' : ''}`}>
        <span className="live-dot" aria-hidden="true" />
        {error ? 'Disconnected' : lastUpdated ? `Updated ${lastUpdated.toLocaleTimeString()}` : 'Connecting…'}
      </div>
    </header>
  );
}

function StrategySelect({ label, value, options, disabled, onChange }) {
  return (
    <label className="strategy-select">
      <span className="muted small">{label}</span>
      <select value={value} disabled={disabled} onChange={(e) => onChange(e.target.value)}>
        {options.map((o) => (
          <option key={o} value={o}>{o === 'ai' ? 'AI' : o === 'rule' ? 'Rule-based' : o}</option>
        ))}
      </select>
    </label>
  );
}
