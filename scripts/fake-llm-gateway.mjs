// Fake OpenAI-compatible chat-completions gateway for testing StockPulse's LLM failure handling
// without a real key. No dependencies:  node scripts/fake-llm-gateway.mjs [port]   (default 9099)
//
// Point a backend at it:  LLM_BASE_URL=http://localhost:9099  LLM_API_KEY=fake
// Switch behaviour:       POST http://localhost:9099/__mode/<mode>
// Inspect calls:          GET  http://localhost:9099/__calls
//
// Mode        Reply                                         Expected StockPulse behaviour
// ok          valid JSON (price +5% / 40 units)             AI suggestion accepted
// fenced      valid JSON inside prose and ```json fences    AI suggestion accepted
// mismatch    price up but direction "DECREASE"             AI suggestion accepted, direction recomputed
// prose       a refusal with no JSON                        rule fallback
// badjson     truncated JSON                                rule fallback
// absurd      price 999999 / quantity 1000000               rule fallback (guardrails)
// zero        price 0 / quantity 0                          rule fallback (guardrails)
// fraction    quantity 12.5                                 rule fallback for reorder
// missing     no "reasoning" field                          rule fallback
// empty       empty completion content                      rule fallback
// http429 / http500 / http401                               rule fallback naming the HTTP status
// slow        answers after 15 s                            rule fallback (read timeout)
// nojsonmode  400 if response_format is sent, ok without    gateway retries without JSON mode
import http from 'node:http';

const port = Number(process.argv[2] || 9099);
let mode = 'ok';
const calls = [];

const completion = (content) => ({
  id: 'fake', object: 'chat.completion', model: 'fake',
  choices: [{ index: 0, finish_reason: 'stop', message: { role: 'assistant', content } }],
});

function answer(isReorder, currentPrice) {
  const up = Math.round(currentPrice * 1.05 * 100) / 100;
  const pricing = (extra = {}) => JSON.stringify({
    recommendedPrice: up, direction: 'INCREASE', confidence: 0.7, reasoning: 'Fake gateway: modest increase.', ...extra,
  });
  const reorder = (extra = {}) => JSON.stringify({
    recommendedQuantity: 40, suggestedLeadTimeDays: 5, confidence: 0.7, reasoning: 'Fake gateway: order 40 units.', ...extra,
  });
  const valid = isReorder ? reorder : pricing;
  switch (mode) {
    case 'fenced': return `Here is my recommendation:\n\`\`\`json\n${valid()}\n\`\`\`\nHope that helps.`;
    case 'mismatch': return isReorder ? reorder() : pricing({ direction: 'DECREASE' });
    case 'prose': return "I'm sorry, I can't help with pricing decisions.";
    case 'badjson': return valid().slice(0, 25);
    case 'absurd': return isReorder ? reorder({ recommendedQuantity: 1000000 }) : pricing({ recommendedPrice: 999999 });
    case 'zero': return isReorder ? reorder({ recommendedQuantity: 0 }) : pricing({ recommendedPrice: 0 });
    case 'fraction': return isReorder ? reorder({ recommendedQuantity: 12.5 }) : pricing();
    case 'missing': return isReorder ? reorder({ reasoning: undefined }) : pricing({ reasoning: undefined });
    case 'empty': return '';
    default: return valid();
  }
}

const server = http.createServer((req, res) => {
  const send = (status, obj) => {
    res.writeHead(status, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify(obj));
  };

  const modeMatch = req.url.match(/^\/__mode\/([a-z0-9]+)$/);
  if (req.method === 'POST' && modeMatch) {
    mode = modeMatch[1];
    calls.length = 0;
    return send(200, { mode });
  }
  if (req.method === 'GET' && req.url === '/__calls') return send(200, { mode, calls });

  if (req.method === 'POST' && req.url === '/v1/chat/completions') {
    let raw = '';
    req.on('data', (chunk) => (raw += chunk));
    req.on('end', () => {
      const body = JSON.parse(raw || '{}');
      const prompt = (body.messages ?? []).map((m) => m.content).join('\n');
      const isReorder = /SITUATION: .*REPLENISHMENT/.test(prompt);
      const currentPrice = Number((prompt.match(/Current price: \$([0-9.]+)/) ?? [])[1] ?? 50);
      calls.push({
        kind: isReorder ? 'reorder' : 'pricing',
        situation: (prompt.match(/SITUATION: ([^\n]+)/) ?? [])[1] ?? null,
        jsonMode: Boolean(body.response_format),
        authorization: req.headers.authorization ? 'present' : 'absent',
        productHeader: req.headers.product ?? null,
      });

      if (mode === 'http429') return send(429, { error: { message: 'rate limited' } });
      if (mode === 'http500') return send(500, { error: { message: 'internal error' } });
      if (mode === 'http401') return send(401, { error: { message: 'invalid key' } });
      if (mode === 'nojsonmode' && body.response_format) {
        return send(400, { error: { message: 'response_format is not supported' } });
      }
      const reply = () => send(200, completion(answer(isReorder, currentPrice)));
      if (mode === 'slow') return setTimeout(reply, 15000);
      reply();
    });
    return;
  }
  send(404, { error: 'not found' });
});

server.listen(port, () => console.log(`fake LLM gateway on http://localhost:${port} (mode: ${mode})`));
