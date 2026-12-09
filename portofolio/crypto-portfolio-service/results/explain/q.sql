\set ON_ERROR_STOP on
EXPLAIN (ANALYZE, BUFFERS, SETTINGS)
WITH h AS (
    SELECT id, symbol, type, quantity, price, created_at,
           ROW_NUMBER() OVER w AS symbol_seq,
           SUM(CASE WHEN type = 'BUY' THEN quantity ELSE -quantity END) OVER w AS running_quantity,
           SUM(CASE WHEN type = 'BUY' THEN -quantity * price ELSE quantity * price END) OVER w AS running_net_cash
    FROM portfolio_transaction
    WHERE portfolio_id = :pid
    WINDOW w AS (PARTITION BY symbol ORDER BY created_at, id
                 ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
)
SELECT * FROM h ORDER BY created_at DESC, id DESC LIMIT :lim;
