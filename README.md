# StockPulse — AI Inventory & Dynamic Pricing Engine

When stock drops below a product's reorder threshold, or demand spikes, StockPulse notices on its own,
asks an AI advisor (or a rule-based fallback) for a **price change** and a **reorder quantity**, and
queues both for a merchandiser to accept or reject. Nothing changes a live price or stock level
without a human clicking Accept.

```
order / stock change ──► commit ──► async agent ──► strategy (AI → rule fallback) ──► PENDING suggestions ──► merchandiser accepts ──► price / stock updated
```

Design decisions and their tradeoffs are in [ADR.md](ADR.md).

## Stack

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3.5, Spring Data JPA, Bean Validation, Flyway |
| Database | PostgreSQL (schema + seed via Flyway migrations) |
| LLM | Any OpenAI-compatible chat-completions endpoint (tested against a LiteLLM gateway) |
| Frontend | React 18 + Vite |

## Run it (about 5 minutes)

**Prerequisites:** JDK 21+, Maven 3.9+, Node 18+, and PostgreSQL 14+ (or Docker).

### 1. Database

Either use an existing Postgres and create the database:

```sql
CREATE DATABASE stockpulse;
```

or start a throwaway one with Docker:

```powershell
docker compose up -d
```

The backend connects to `jdbc:postgresql://localhost:5432/stockpulse` as `postgres` / `postgres` by
default. Override with `DB_URL`, `DB_USER`, `DB_PASSWORD`. Flyway creates the tables and loads the
8 seed products on first start.

### 2. Backend (port 8080)

```powershell
cd backend
mvn spring-boot:run
```

**Without an LLM configured, everything still works**: the AI strategies fail fast and every
suggestion falls back to the rule-based strategy, labelled as a fallback with the reason. To enable
the AI advisor, set these before starting:

| Variable | Example | Notes |
|---|---|---|
| `LLM_BASE_URL` | `https://your-gateway.example.com` | OpenAI-compatible base URL; `/v1/chat/completions` is appended |
| `LLM_API_KEY` | `sk-...` | Sent as `Authorization: Bearer`. **Never commit it.** |
| `LLM_MODEL` | `gpt-5.6-luna-azure-payg-global` | Default shown |
| `LLM_PRODUCT_HEADER` | `PC1` | Sent as a `product` header, required by our gateway; leave empty for others |
| `PRICING_STRATEGY` / `REORDER_STRATEGY` | `ai` or `rule` | Initial strategy; switchable at runtime |

```powershell
$env:LLM_BASE_URL = "https://your-gateway.example.com"
$env:LLM_API_KEY = "<your key>"
mvn spring-boot:run
```

The startup log says either `LLM gateway configured: model=...` or `LLM gateway not configured`.

### 3. Frontend (port 5173)

```powershell
cd frontend
npm install
npm run dev
```

Open http://localhost:5173. The Vite dev server proxies `/api/*` to the backend on 8080
(override with `VITE_API_TARGET`).

> On machines whose Application Control policy blocks Rollup's native binary, `package.json`
> already pins Rollup's official WebAssembly build via `overrides`, so no native module is loaded.

## Demo path

1. In the console, click **Sell 1** on **PRD-003 Organic Cotton T-Shirt** (stock 8, threshold 15).
   The request returns immediately.
2. Within a few seconds, a pricing and a reorder suggestion appear in the review queue with an
   **Inventory low** badge, the strategy that produced them, a confidence bar and the reasoning.
3. Click **Accept price**: the product's price updates; any older pending price suggestion for the
   product is marked superseded. **Accept reorder** adds the quantity to stock as a simulated inbound
   shipment, and the product returns to **Active** when nothing is left to review.
4. Demand spike: click **Sell 1** on **PRD-008 Hoodie** 8 times. Its velocity passes 3× the
   apparel peer average (15 → 23 vs threshold 22.5, after the PRD-003 sale above) and **Demand spike** suggestions appear alongside
   the inventory-low ones.
5. Switch **Pricing** to *Rule-based* in the header: the next suggestion uses the rule strategy, with
   no restart.

On startup, PRD-003 (seeded as `PRICE_REVIEW_PENDING` with nothing to review) gets **Initial review**
suggestions automatically.

## API

All endpoints are also in [`backend/requests.http`](backend/requests.http), ready to run from VS Code
or IntelliJ.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/products` | Create a product (fires INITIAL suggestions if stock starts below threshold) |
| `GET` | `/products?status=&category=` | Filterable catalog |
| `GET` | `/products/{id}` | One product |
| `PATCH` | `/products/{id}/stock` | `{"stockLevel": n}`; fires the agent if below threshold |
| `POST` | `/products/{id}/orders` | Simulated sale, `{"quantity": n}` optional (default 1) |
| `GET` | `/products/{id}/inventory-history` | Stock ledger (order, adjustment, inbound) |
| `POST` | `/products/{id}/suggest-pricing` | On-demand pricing suggestion (MANUAL) |
| `POST` | `/products/{id}/suggest-reorder` | On-demand reorder suggestion (MANUAL) |
| `GET` | `/pricing-suggestions?status=&productId=` | Review queue / history |
| `GET` | `/reorder-suggestions?status=&productId=` | Review queue / history |
| `PATCH` | `/pricing-suggestions/{id}` | `{"status": "ACCEPTED" \| "REJECTED"}`; accept updates the price |
| `PATCH` | `/reorder-suggestions/{id}` | `{"status": "ACCEPTED" \| "REJECTED"}`; accept adds stock |
| `GET` / `PUT` | `/config/strategy` | Read or switch the active pricing / reorder strategy |

Errors are RFC 7807 problem details: `400` validation (with per-field `errors`), `404` unknown id,
`409` overselling, duplicate SKU, or deciding a suggestion that is no longer pending.

## Tests

```powershell
cd backend
mvn test
```

Unit tests cover the deterministic parts: price and quantity guardrails, LLM JSON parsing, the rule
strategies, and spike detection.

Two end-to-end scripts in `scripts/` run against a live backend (Windows PowerShell 5.1 or 7):

| Script | What it checks |
|---|---|
| `api-smoke-test.ps1` | 35 checks: both triggers, async agent, dedupe, accept/reject side effects, runtime strategy switch, every error code. Needs a fresh seed; works with or without an LLM. |
| `llm-failure-test.ps1` | 36 checks: with `fake-llm-gateway.mjs` standing in for the LLM, forces prose, broken JSON, absurd and zero values, fractional quantities, missing fields, empty replies, HTTP 429/500/401, timeouts and a gateway without JSON mode, and checks each one falls back to the rule strategy with the right reason. No real key needed. |

The failure test runs on its own database and port, so your demo data is untouched:

```powershell
node scripts/fake-llm-gateway.mjs 9099
```
```powershell
# in another terminal, after: CREATE DATABASE stockpulse_test;
$env:LLM_BASE_URL = "http://localhost:9099"; $env:LLM_API_KEY = "fake"
$env:DB_URL = "jdbc:postgresql://localhost:5432/stockpulse_test"
java -jar backend\target\stockpulse-backend-0.1.0.jar --server.port=8082 --llm.read-timeout=5s
```
```powershell
.\scripts\llm-failure-test.ps1 -Api http://localhost:8082
```

The jar comes from `mvn package` in `backend`.

## Project layout

```
backend/src/main/java/com/stockpulse/
  product/      Product entity, stock changes, inventory ledger, REST API
  suggestion/   Pricing/reorder suggestions, generation (dedupe + persist), accept/reject, queries
  advisor/      Strategy contracts, registry (runtime switch), validation, fallback
    rule/       Rule-based pricing and reorder
    ai/         Trigger-specific prompts, LLM JSON parsing, AI strategies
  llm/          OpenAI-compatible gateway client
  agent/        Async event listener, signal detection, startup reconciliation
  config/       Strategy switch endpoint, CORS, typed properties
  common/       Enums, exceptions, global error handler
backend/src/main/resources/db/migration/   V1 schema, V2 seed
frontend/src/  React console (review queue, catalog, recent decisions)
scripts/       End-to-end API test, LLM failure test, fake LLM gateway
```
