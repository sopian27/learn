-- =========================================
-- Table: portfolio
-- =========================================
CREATE TABLE portfolio (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);


-- =========================================
-- Table: position
-- =========================================
CREATE TABLE position (
    id BIGSERIAL PRIMARY KEY,
    portfolio_id BIGINT NOT NULL,
    symbol VARCHAR(20) NOT NULL,
    quantity NUMERIC(38, 18) NOT NULL DEFAULT 0,
    total_cost NUMERIC(38, 18) NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT fk_position_portfolio
        FOREIGN KEY (portfolio_id)
        REFERENCES portfolio(id),

    CONSTRAINT uq_position_portfolio_symbol
        UNIQUE (portfolio_id, symbol),

    CONSTRAINT chk_position_quantity
        CHECK (quantity >= 0),

    CONSTRAINT chk_position_total_cost
        CHECK (total_cost >= 0)
);


-- =========================================
-- Table: transaction
-- =========================================
-- NOTE:
-- "transaction" is a reserved keyword in PostgreSQL.
-- Use "portfolio_transaction" instead.
CREATE TABLE portfolio_transaction (
    id BIGSERIAL PRIMARY KEY,
    portfolio_id BIGINT NOT NULL,
    symbol VARCHAR(20) NOT NULL,
    type VARCHAR(10) NOT NULL,
    quantity NUMERIC(38, 18) NOT NULL,
    price NUMERIC(38, 18) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_transaction_portfolio
        FOREIGN KEY (portfolio_id)
        REFERENCES portfolio(id),

    CONSTRAINT uq_transaction_portfolio_idempotency
        UNIQUE (portfolio_id, idempotency_key),

    CONSTRAINT chk_transaction_quantity
        CHECK (quantity > 0),

    CONSTRAINT chk_transaction_price
        CHECK (price > 0),

    CONSTRAINT chk_transaction_type
        CHECK (type IN ('BUY', 'SELL'))
);


-- =========================================
-- Indexes
-- =========================================
CREATE INDEX idx_position_portfolio_id
    ON position(portfolio_id);

CREATE INDEX idx_transaction_portfolio_created_at
    ON portfolio_transaction(portfolio_id, created_at DESC);