-- StockPulse schema. Flyway owns it; Hibernate only validates.

CREATE SEQUENCE product_id_seq START 100;

CREATE TABLE products (
    id                VARCHAR(32)    PRIMARY KEY,
    sku               VARCHAR(64)    NOT NULL UNIQUE,
    name              VARCHAR(200)   NOT NULL,
    category          VARCHAR(20)    NOT NULL,
    current_price     NUMERIC(10, 2) NOT NULL CHECK (current_price > 0),
    stock_level       INTEGER        NOT NULL CHECK (stock_level >= 0),
    reorder_threshold INTEGER        NOT NULL CHECK (reorder_threshold >= 0),
    demand_velocity   INTEGER        NOT NULL DEFAULT 0 CHECK (demand_velocity >= 0),
    status            VARCHAR(30)    NOT NULL,
    -- Sprint 2 seams: margin guardrails and supplier catalog. Nullable until populated.
    cost_price        NUMERIC(10, 2),
    margin_floor      NUMERIC(5, 4),
    supplier_id       VARCHAR(64),
    version           BIGINT         NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE TABLE pricing_suggestions (
    id                BIGSERIAL      PRIMARY KEY,
    product_id        VARCHAR(32)    NOT NULL REFERENCES products (id),
    current_price     NUMERIC(10, 2) NOT NULL,
    recommended_price NUMERIC(10, 2) NOT NULL,
    direction         VARCHAR(10)    NOT NULL,
    confidence        DOUBLE PRECISION NOT NULL,
    reasoning         TEXT           NOT NULL,
    status            VARCHAR(20)    NOT NULL,
    trigger_reason    VARCHAR(20)    NOT NULL,
    strategy_name     VARCHAR(40)    NOT NULL,
    fallback_reason   TEXT,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    decided_at        TIMESTAMPTZ
);

CREATE TABLE reorder_suggestions (
    id                   BIGSERIAL   PRIMARY KEY,
    product_id           VARCHAR(32) NOT NULL REFERENCES products (id),
    current_stock        INTEGER     NOT NULL,
    recommended_quantity INTEGER     NOT NULL CHECK (recommended_quantity > 0),
    lead_time_days       INTEGER     NOT NULL,
    confidence           DOUBLE PRECISION NOT NULL,
    reasoning            TEXT        NOT NULL,
    status               VARCHAR(20) NOT NULL,
    trigger_reason       VARCHAR(20) NOT NULL,
    strategy_name        VARCHAR(40) NOT NULL,
    fallback_reason      TEXT,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_at           TIMESTAMPTZ
);

-- Idempotency guard for the agentic loop: at most one PENDING suggestion per
-- product + trigger + suggestion type. Concurrent triggers race on this index,
-- not on an application-level "exists?" check.
CREATE UNIQUE INDEX ux_pricing_one_pending
    ON pricing_suggestions (product_id, trigger_reason) WHERE status = 'PENDING';
CREATE UNIQUE INDEX ux_reorder_one_pending
    ON reorder_suggestions (product_id, trigger_reason) WHERE status = 'PENDING';

CREATE INDEX ix_pricing_status ON pricing_suggestions (status);
CREATE INDEX ix_reorder_status ON reorder_suggestions (status);

-- Append-only stock ledger: every stock change and why.
CREATE TABLE inventory_snapshots (
    id             BIGSERIAL   PRIMARY KEY,
    product_id     VARCHAR(32) NOT NULL REFERENCES products (id),
    previous_stock INTEGER     NOT NULL,
    new_stock      INTEGER     NOT NULL,
    delta          INTEGER     NOT NULL,
    change_type    VARCHAR(20) NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_snapshots_product ON inventory_snapshots (product_id, created_at);
