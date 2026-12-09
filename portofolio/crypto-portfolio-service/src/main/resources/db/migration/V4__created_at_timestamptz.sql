-- V1 wrote created_at as TIMESTAMP. pgjdbc sets the session TimeZone to the JVM zone, so the existing
-- values are Asia/Jakarta wall-clock (rows 2026-12-08 14:41-14:56 predate the 15:01 +0700 commit; UTC would not).
ALTER TABLE portfolio
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'Asia/Jakarta';

ALTER TABLE portfolio_transaction
    ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'Asia/Jakarta';
