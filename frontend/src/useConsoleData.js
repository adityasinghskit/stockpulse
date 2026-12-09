import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from './api.js';

const POLL_MS = 3000;

/**
 * Polls the backend every few seconds. Suggestions from the agentic loop arrive
 * asynchronously after a sale, so polling is how they surface in the console.
 * Also tracks which suggestion ids are new since the previous poll, for highlighting.
 */
export function useConsoleData() {
  const [data, setData] = useState({ products: [], pricing: [], reorder: [], strategy: null });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [lastUpdated, setLastUpdated] = useState(null);
  const [newIds, setNewIds] = useState(new Set());
  const seen = useRef(null);

  const refresh = useCallback(async () => {
    try {
      const [products, pricing, reorder, strategy] = await Promise.all([
        api.products(),
        api.pricingSuggestions(),
        api.reorderSuggestions(),
        api.strategy(),
      ]);

      const ids = new Set([...pricing.map((s) => `p${s.id}`), ...reorder.map((s) => `r${s.id}`)]);
      if (seen.current) {
        const fresh = [...ids].filter((id) => !seen.current.has(id));
        if (fresh.length) {
          setNewIds(new Set(fresh));
          setTimeout(() => setNewIds(new Set()), 4000);
        }
      }
      seen.current = ids;

      setData({ products, pricing, reorder, strategy });
      setError(null);
      setLastUpdated(new Date());
    } catch (e) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
    const timer = setInterval(refresh, POLL_MS);
    return () => clearInterval(timer);
  }, [refresh]);

  return { ...data, loading, error, lastUpdated, newIds, refresh };
}
