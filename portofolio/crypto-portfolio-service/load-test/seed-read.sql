-- Seeds portfolio_read for load-test/read.js. ids 1-90 shallow (1.000 tx), ids 91-100 deep (20.000 tx).
-- Run on an empty DB after Flyway: psql -U portfolio -d portfolio_read -f load-test/seed-read.sql
INSERT INTO portfolio (name) SELECT 'read-' || g FROM generate_series(1, 100) g;
INSERT INTO position (portfolio_id, symbol, quantity, total_cost)
SELECT p.id, s.symbol, 1000, 1000 * s.price
FROM portfolio p, (VALUES ('BTC', 60000), ('ETH', 3000)) AS s(symbol, price);
INSERT INTO portfolio_transaction (portfolio_id, symbol, type, quantity, price, idempotency_key, created_at)
SELECT p.id, CASE WHEN n % 2 = 0 THEN 'BTC' ELSE 'ETH' END,
       CASE WHEN n % 5 = 0 THEN 'SELL' ELSE 'BUY' END,
       1 + (n % 7), 100 + (n % 1000), 'seed-' || n, now() - make_interval(secs => 100000 - n)
FROM portfolio p, generate_series(1, CASE WHEN p.id > 90 THEN 20000 ELSE 1000 END) n;
INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
VALUES (now(), now(), 60000, 'BTC', 'usd'), (now(), now(), 3000, 'ETH', 'usd');
ANALYZE;
