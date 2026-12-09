# StockPulse — Architecture Decision Record

Each entry: **Context → Options → Decision → Tradeoffs**. Paths are relative to
`backend/src/main/java/com/stockpulse/` unless stated.

---

## ADR-1 · Where commerce logic lives

**Context.** A single `ProductService` could easily end up holding pricing rules, reorder maths, LLM
calls, event handling and persistence. That class would be hard to test and every sprint 2 feature
would touch it.

**Options.**
1. Service layer holds everything.
2. Rich domain model holds everything.
3. Split by responsibility: entities own their invariants, a dedicated advisor computes
   recommendations, application services orchestrate and persist.

**Decision.** Option 3.
- **Entities own invariants.** `product/Product` rejects negative stock and derives its own status
  (`common/ProductStatus.derive`: out-of-stock wins, then review-pending, else active).
  `suggestion/Suggestion` owns the review state machine (`PENDING → ACCEPTED | REJECTED | SUPERSEDED`)
  and refuses to transition anything that is not pending.
- **`advisor/` computes, never persists.** Strategies take an immutable `AdvisorContext` (a snapshot of
  the product plus its category baseline) and return a recommendation. `RecommendationService` runs the
  active strategy, validates the output, and falls back. No repositories, no HTTP, no events.
- **Application services orchestrate.** `suggestion/SuggestionGenerationService` (dedupe → advise →
  persist), `suggestion/SuggestionDecisionService` (the human checkpoint), `product/ProductService`
  (stock changes, ledger, events).
- **`agent/` only decides when to act** (see ADR-5).

The product module needs to know whether a product has pending suggestions to derive its status, but
suggestions depend on products. A one-method port, `product/PendingSuggestionLookup`, implemented in
`suggestion/`, keeps the dependency pointing one way.

**Tradeoffs.** More classes than a single service. The advisor cannot look anything up for itself: any
new input (competitor prices, say) must be added to `AdvisorContext` by `AdvisorContextFactory`. That is
deliberate, since it keeps strategies pure and trivially unit-testable.

---

## ADR-2 · Split pricing and reorder contracts, not one unified AI call

**Context.** Every trigger needs a pricing and a reorder recommendation. One LLM prompt could return
both, at half the latency and cost.

**Options.**
1. One `CommerceAdvisor` returning `{pricing, reorder}` from one prompt.
2. Two contracts, `advisor/PricingStrategy` and `advisor/ReorderStrategy`, sharing the `AdvisorContext`
   input, with two LLM calls.

**Decision.** Option 2.
- **Independent fallback.** If the model returns a sane reorder but an absurd price, only pricing falls
  back to rules. With one call, one bad field poisons both, or partial-acceptance logic is needed.
- **Sprint 2 fit.** `CompetitorAwareStrategy` is a pricing concern only. With split contracts it
  implements one small interface and does not have to produce reorder numbers.
- **Clearer prompts.** Each prompt asks one question. Pricing and reorder reasoning differ
  (margin vs conversion, as opposed to lead-time demand and safety stock), and a combined prompt dilutes both.
- **Independent switching.** Pricing can run on AI while reorder stays on rules (`/config/strategy`).

**Tradeoffs.** Two LLM round trips per trigger, roughly twice the tokens. Acceptable because the agentic
path is asynchronous (ADR-5), so the merchandiser never waits on it. The two answers are not
guaranteed to be mutually consistent (e.g. "clear stock" pricing alongside a large reorder). The
shared fact sheet in `advisor/ai/PromptFactory` gives both calls the same numbers, which limits drift.

---

## ADR-3 · Runtime strategy switching with a registry

**Context.** The active strategy must change without a restart, and the HTTP endpoints and the async
loop must both pick it up.

**Options.**
1. `@ConditionalOnProperty` beans (needs a restart).
2. Spring Cloud `@RefreshScope` (adds a dependency and config-server semantics for one setting).
3. A registry of all strategy beans by name, with the active one held in an atomic reference.

**Decision.** Option 3: `advisor/StrategyRegistry`.
- Spring injects every `PricingStrategy` / `ReorderStrategy` bean; the registry keys them by `name()`.
- The initial choice comes from config (`stockpulse.strategy.*`, env `PRICING_STRATEGY` /
  `REORDER_STRATEGY`). `PUT /config/strategy` (`config/StrategyConfigController`) swaps the reference.
  An unknown name is a 400 that lists the valid names.
- Both callers go through `RecommendationService`, which reads the registry per call, so a switch
  takes effect on the very next recommendation on any thread.
- **Adding a strategy = one `@Component` implementing the interface.** It appears in `/config/strategy`
  automatically. No existing class changes.

**Tradeoffs.** The switch is in memory: a restart returns to the configured default, and with several
instances each would need the call. Fine for one instance; a multi-node deployment would persist the
choice in the database.

---

## ADR-4 · LLM failure handling and guardrails

**Context.** LLM calls time out, hit quotas, return prose instead of JSON, or recommend $0 or
$999,999. The async path must never drop a trigger silently.

**Options.**
1. Trust the model's JSON; let errors surface.
2. Retry the LLM until it returns something valid.
3. Validate deterministically and fall back to the rule strategy on any failure, recording why.

**Decision.** Option 3, in layers:
1. **Transport** (`llm/LlmGateway`): 5s connect / 45s read timeouts. HTTP 429, 401/403, timeouts and
   empty completions become `LlmException` with a readable reason. If the gateway rejects
   `response_format: json_object`, it retries once without it and remembers.
   No URL or key configured → fail fast, no network call.
2. **Parsing** (`advisor/ai/LlmJsonParser`): tolerant of code fences and surrounding prose (it extracts
   the outermost `{…}`); strict on fields. A required field missing, a non-numeric price, or a fractional
   reorder quantity (12.5) is rejected.
3. **Guardrails** (`advisor/RecommendationValidator`), applied to every strategy's output:
   - price > 0 and within **[0.5×, 1.5×]** of the current price;
   - not below the margin floor when cost data exists (the sprint 2 seam, see ADR-6);
   - `direction` is **recomputed** from the two prices, never trusted from the model;
   - confidence clamped to [0, 1]; reasoning required, truncated to 2,000 characters;
   - reorder quantity an integer in [1, max(10, threshold × 10)], lead time in [1, 60] days.
4. **Fallback** (`advisor/RecommendationService`): any exception from layers 1–3 → the rule strategy,
   whose output is *clamped* into the same bounds rather than rejected, since the fallback must always
   produce something. The suggestion is stored with `strategyName = "rule"` and a `fallbackReason`
   (e.g. `ai: LLM rate limit / quota exceeded (HTTP 429)`). The console shows it as "Rule · fallback".

**Tradeoffs.** A ±50% band blocks legitimate extreme moves (a true clearance at −70%); that is a
deliberate guardrail, configurable in `application.yml`. No retries: a transient LLM blip yields a
rule-based suggestion rather than a delayed AI one. That is a better outcome for an approval queue
than nothing, and the merchandiser can re-run it on demand.

---

## ADR-5 · Agentic loop: event-driven, after commit, idempotent

**Context.** Stock updates and orders must return immediately. Recommendations must follow
automatically from the change itself (not from a timer), at most once per product, trigger and type.

**Options.**
1. Call the advisor inline in the request (blocks on the LLM).
2. A scheduled poller scanning for low stock (fires because time passed, not because something changed).
3. Domain events handled asynchronously after commit.
4. A message broker (Kafka/RabbitMQ).

**Decision.** Option 3.
- `ProductService` publishes `product/ProductChangedEvent` (previous/new stock and velocity) on every
  stock change: order, adjustment, creation, inbound reorder.
- `agent/RecommendationAgent` handles it with `@TransactionalEventListener(AFTER_COMMIT)` + `@Async`.
  **AFTER_COMMIT** means the agent reads committed stock and never acts on a rolled-back order.
  **@Async** means the endpoint has already returned (measured: about 90 ms for an order).
- `agent/SignalDetector` decides which triggers fire, from fresh committed state:
  - **INVENTORY_LOW**: stock < reorder threshold (**INITIAL** for a newly created product).
  - **DEMAND_SPIKE**: velocity rose *and* exceeds 3× the category peer average. The average
    **excludes the product itself**; otherwise a spiking product raises its own baseline. A floor of
    1 order/24h keeps idle categories from flagging every sale.
- **AGT-3 (two triggers, one handler or two?)** One handler; each fired trigger produces its own
  pricing + reorder pair, so a product can carry both badges. The two prompts differ (ADR-7).
  Pricing and reorder run in separate try blocks, so one failing never loses the other.
- **Idempotency, two layers.**
  - *Cheap pre-check* in `SuggestionGenerationService`: skip if a PENDING suggestion already exists for
    the product + trigger + type, before paying for an LLM call.
  - *Real guard*: partial unique indexes in `V1__schema.sql` —
    `UNIQUE (product_id, trigger_reason) WHERE status = 'PENDING'` per suggestion table. Two concurrent
    triggers both pass the pre-check; the second insert fails and is logged as "concurrent trigger
    already queued one". This race was observed in testing and handled.
- **No DB transaction is held during the LLM call**: build the context (short read) → call the strategy
  → persist (short write via `TransactionTemplate`).
- Executor (`agent/AsyncConfig`): 4–8 threads, queue of 200, `CallerRunsPolicy`. Under overload the
  request thread does the work rather than the trigger being dropped.
- `agent/StartupReconciler` queues INITIAL suggestions for products flagged `PRICE_REVIEW_PENDING` with
  nothing to review (the seeded PRD-003), repairing that inconsistent state.

**Tradeoffs.** In-process events are not durable: if the JVM dies between commit and the listener
running, that trigger is lost. The next change to the product re-fires it, and the startup reconciler
covers the review-pending case. A transactional outbox (or a broker) is the fix if that ever matters;
it was deferred as disproportionate for one service. Hibernate still logs the expected unique-index
violation at ERROR level; I kept it rather than silence SQL errors globally.

---

## ADR-6 · Human checkpoint and accept side effects

**Context.** The system proposes; humans publish prices and receive stock. Accepting one suggestion
can make others stale (AGT-4).

**Decision.** `suggestion/SuggestionDecisionService` is the **only** code path that changes a price or
adds stock on a suggestion's behalf, in one transaction with the status change:
- **Accept pricing** → `Product.applyPrice`. Every *other* pending pricing suggestion for that product
  becomes **SUPERSEDED**, because it was computed against the old price.
- **Accept reorder** → `Product.receiveInbound` (simulated shipment), an `INBOUND` ledger row, other
  pending reorders superseded, and a `ProductChangedEvent` so the agent re-evaluates the new stock.
- **Reject** → status only.
- Product status is re-derived after every decision: it returns to **ACTIVE** only when nothing of
  either type is pending and stock > 0.
- `@Version` on `Product` makes a concurrent order and accept fail cleanly with 409 instead of losing
  an update. The agent's own status write is a version-free targeted update
  (`ProductRepository.updateStatus`), so queuing a suggestion never makes a merchandiser's request fail.
- A repeated **MANUAL** request supersedes the previous pending MANUAL suggestion of that type: asking
  again means "give me a fresh answer".

**Tradeoffs.** `SUPERSEDED` is a fourth state beyond the brief's `PENDING → ACCEPTED | REJECTED`; it keeps
the audit trail honest ("never decided, overtaken") instead of faking a rejection. After an inbound
reorder, a pending *pricing* suggestion raised for low stock stays pending even though stock is now
healthy. It is left for the human to reject rather than auto-closed, because the system never
discards a decision on the merchandiser's behalf.

---

## ADR-7 · Two prompts: inventory-low and demand-spike are different decisions

**Context.** Low stock is ambiguous (raise the price to protect scarce units, or discount to clear a
slow mover). A spike asks something else: capture willingness to pay without killing momentum.

**Decision.** `advisor/ai/PromptFactory` builds a prompt per trigger and suggestion type (six in all).
Only the **fact sheet** is shared: price, stock vs threshold, velocity vs peers as a multiple, days of
cover, cost if known. That way both prompts reason from identical numbers.
- **INVENTORY_LOW pricing** frames three named options. **PROTECT** (raise 3–15%, when demand is at or
  above peers and days of cover < lead time), **CLEAR** (cut 5–20%, when demand is weak, so the low stock
  is leftover rather than scarce), and **HOLD** (conflicting signals, or zero stock). The reasoning must
  name the option and the tradeoff.
- **DEMAND_SPIKE pricing** asks the model to state whether the spike is likely **sustained or transient**.
  It defaults to a modest 3–10% capture, allows 10–15% only when stock is also scarce at the spike
  rate, forbids discounting, and asks for confidence of 0.8 or less unless stock scarcity also supports
  the move, because one 24h reading is thin evidence.
- **Reorder prompts** give the rule baseline as a reference and ask the model to improve on it: cover
  lead-time demand plus safety stock (low stock), or size on demand that will *persist*, with an
  explicit decay assumption (spike).
- The allowed price band and quantity limits are stated *in* the prompt, so the model aims inside the
  guardrails that ADR-4 enforces anyway.

**Tradeoffs.** Longer prompts (more tokens per call). The model never sees competitor prices or
seasonality, and is told not to invent them. Its confidence is self-reported, not calibrated.

---

## ADR-8 · Persistence: PostgreSQL + Flyway

**Context.** The brief allows H2 or Postgres; the idempotency guard needs a partial unique index.

**Decision.** PostgreSQL, schema and seed owned by Flyway (`db/migration/V1__schema.sql`,
`V2__seed.sql`). Hibernate runs with `ddl-auto: validate`, so the entities are checked against the real
schema at startup. Money is `NUMERIC(10,2)` ↔ `BigDecimal`. Product ids are strings (`PRD-001`) to
match the seed; new ones come from a sequence (`PRD-100`, …).

**Tradeoffs.** Reviewers need Postgres running (a `docker-compose.yml` is provided). Partial indexes are
Postgres-specific; on H2 the same guarantee would need a nullable `dedupe_key` column with a plain
unique constraint.

---

## ADR-9 · Extensibility seams and deliberate exclusions

**Sprint 2 seams already in the code.**

| Sprint 2 item | Where it plugs in |
|---|---|
| `CompetitorAwareStrategy` | New `@Component` implementing `advisor/PricingStrategy`; add competitor prices to `AdvisorContext` via `suggestion/AdvisorContextFactory`. Selectable through `/config/strategy` with no other change. |
| Margin floors | `Product.costPrice` + `marginFloor` columns exist (nullable). `AdvisorContext.marginFloorPrice()` computes the floor; `RecommendationValidator` already rejects AI prices below it and clamps fallback prices up to it; `PromptFactory` states it to the model. Populating the data turns it on. |
| Supplier catalog | `Product.supplierId` column exists; a reorder strategy can read it from the context. |
| Category pricing caps | Replace the global band in `RecommendationValidator.minPrice/maxPrice` with a per-category lookup. |
| Price-change cooldown | A check in `SuggestionGenerationService.alreadyQueued` against the last `decidedAt` for the product. |

**Deliberately excluded, as priority calls.**
- **SSE token streaming (bonus):** the agentic path is async, so streaming only helps the manual
  button. The loop, guardrails and fallback carry more evaluation weight.
- **Velocity time-window decay:** `demandVelocity` is a counter ("orders in the last 24h" is not aged
  out). The `inventory_snapshots` ledger already records every order with a timestamp, so a windowed
  count is a query away when needed.
- **Auth, pagination, catalog CRUD beyond create:** out of sprint scope per the brief.
- **Transactional outbox for events:** see ADR-5.
- **Integration tests with Testcontainers:** unit tests cover the deterministic logic; the API and loop
  were exercised end to end against real Postgres with a scripted suite (36 checks: triggers, dedupe,
  spike, accept/reject side effects, strategy switch, error codes).

---

## ADR-10 · Frontend: React 18 + Vite

**Decision.** React 18 with Vite. It is a single polling page, and React with hooks needs the least
ceremony. A Vite dev proxy forwards `/api` to the backend, so the browser makes no cross-origin calls
(CORS for 5173/4200 is still configured on the backend). The console polls every 3s, which is how
asynchronously queued suggestions surface, and highlights newly arrived cards.

**Tradeoffs.** Polling rather than server push: simple and adequate for one merchandiser, wasteful at
scale (SSE or WebSocket would replace it). Rollup's native binary was blocked by the workstation's
application control policy, so `package.json` pins Rollup's official WebAssembly build; builds are
slightly slower.
