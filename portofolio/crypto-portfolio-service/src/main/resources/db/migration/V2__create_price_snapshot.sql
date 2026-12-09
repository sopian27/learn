-- =========================================
-- Table: price_snapshot
-- =========================================
CREATE TABLE price_snapshot (
    id BIGSERIAL PRIMARY KEY,
    fetched_at TIMESTAMPTZ NOT NULL,
    -- CoinGecko's own price time; this is the priceAsOf and the stale-check basis. fetched_at is only our poll time.
    last_updated_at TIMESTAMPTZ NOT NULL,
    price NUMERIC(38, 18) NOT NULL,
    -- Ticker (BTC), same as position.symbol. CoinGecko id (bitcoin) is mapped in the fetch client, never stored.
    symbol VARCHAR(20) NOT NULL,
    vs_currency VARCHAR(10) NOT NULL,

    CONSTRAINT chk_price_snapshot_price
        CHECK (price > 0),

    -- A provider time in the future gives a negative age, so the row would look FRESH forever. 1 minute absorbs clock skew.
    CONSTRAINT chk_price_snapshot_last_updated_not_future
        CHECK (last_updated_at <= fetched_at + INTERVAL '1 minute'),

    CONSTRAINT chk_price_snapshot_symbol_upper
        CHECK (symbol = UPPER(symbol)),

    -- Lowercase, same as CoinGecko's vs_currencies param; otherwise usd/USD become two partitions.
    CONSTRAINT chk_price_snapshot_vs_currency_lower
        CHECK (vs_currency = LOWER(vs_currency)),

    -- Also serves the "latest snapshot per symbol" lookup (btree scans backward).
    CONSTRAINT uq_price_snapshot_symbol_currency_fetched
        UNIQUE (symbol, vs_currency, fetched_at)
);
