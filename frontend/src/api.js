// Thin client for the StockPulse backend. All paths go through the Vite proxy at /api.
const BASE = '/api';

async function request(method, path, body) {
  let res;
  try {
    res = await fetch(BASE + path, {
      method,
      headers: body !== undefined ? { 'Content-Type': 'application/json' } : undefined,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error('Cannot reach the backend. Is it running on port 8080?');
  }

  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = null;
  }

  if (!res.ok) {
    // The backend always answers errors with a JSON ProblemDetail; an empty/non-JSON error
    // body means the Vite proxy could not reach it at all.
    if (data === null || res.status === 502 || res.status === 504) {
      throw new Error('Backend is not responding (proxy error). Is it running on port 8080?');
    }
    const fieldErrors = data?.errors
      ? Object.entries(data.errors).map(([field, msg]) => `${field}: ${msg}`).join('; ')
      : null;
    throw new Error(fieldErrors || data?.detail || `${res.status} ${res.statusText}`);
  }
  return data;
}

export const api = {
  products: () => request('GET', '/products'),
  // Without a status filter these return the 200 most recent suggestions of every status,
  // which feeds both the review queue (PENDING) and the recent-decisions list.
  pricingSuggestions: () => request('GET', '/pricing-suggestions'),
  reorderSuggestions: () => request('GET', '/reorder-suggestions'),
  strategy: () => request('GET', '/config/strategy'),
  setStrategy: (change) => request('PUT', '/config/strategy', change),

  order: (productId, quantity = 1) => request('POST', `/products/${productId}/orders`, { quantity }),
  setStock: (productId, stockLevel) => request('PATCH', `/products/${productId}/stock`, { stockLevel }),
  suggestPricing: (productId) => request('POST', `/products/${productId}/suggest-pricing`),
  suggestReorder: (productId) => request('POST', `/products/${productId}/suggest-reorder`),

  decidePricing: (id, status) => request('PATCH', `/pricing-suggestions/${id}`, { status }),
  decideReorder: (id, status) => request('PATCH', `/reorder-suggestions/${id}`, { status }),
};
