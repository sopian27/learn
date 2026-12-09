package dev.cryptoportfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.cryptoportfolio.price.PriceSnapshotPurgeJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class PriceSnapshotSchemaTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PriceSnapshotPurgeJob purgeJob;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM price_snapshot");
    }

    private int insert(String symbol, String vsCurrency, String price, String fetchedAt, String lastUpdatedAt) {
        return jdbc.update("""
                INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                VALUES (?::timestamptz, ?::timestamptz, ?::numeric, ?, ?)
                ON CONFLICT DO NOTHING
                """, fetchedAt, lastUpdatedAt, price, symbol, vsCurrency);
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM price_snapshot", Integer.class);
    }

    @Test
    void rejectsLastUpdatedBeyondOneMinuteAheadOfFetchedAt() {
        assertThatThrownBy(() -> insert("BTC", "usd", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:01:01Z"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_price_snapshot_last_updated_not_future");
        assertThat(insert("BTC", "usd", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:01:00Z")).isEqualTo(1);
    }

    @Test
    void createdAtColumnsAreTimestamptz() {
        var types = jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = 'public' AND column_name = 'created_at'
                  AND table_name IN ('portfolio', 'portfolio_transaction')
                  AND data_type = 'timestamp with time zone'
                """, String.class);
        assertThat(types).containsExactlyInAnyOrder("portfolio", "portfolio_transaction");
    }

    @Test
    void rejectsNonPositivePrice() {
        assertThatThrownBy(() -> insert("BTC", "usd", "0", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_price_snapshot_price");
        assertThatThrownBy(() -> insert("BTC", "usd", "-1", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_price_snapshot_price");
    }

    @Test
    void rejectsLowercaseSymbolAndUppercaseVsCurrency() {
        assertThatThrownBy(() -> insert("btc", "usd", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_price_snapshot_symbol_upper");
        assertThatThrownBy(() -> insert("BTC", "USD", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_price_snapshot_vs_currency_lower");
    }

    @Test
    void sameFetchedAtRetryYieldsOneRow() {
        assertThat(insert("BTC", "usd", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z")).isEqualTo(1);
        assertThat(insert("BTC", "usd", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z")).isZero();
        assertThat(count()).isEqualTo(1);
    }

    // UNIQUE only dedupes an identical fetched_at; two replicas polling at different instants both insert.
    // That gap is why ShedLock is needed (ADR 0003). Does not prove the poller uses one fetched_at per cycle.
    @Test
    void differentFetchedAtForSameKeyYieldsTwoRows() {
        assertThat(insert("BTC", "usd", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z")).isEqualTo(1);
        assertThat(insert("BTC", "usd", "100", "2026-01-01T00:00:01Z", "2026-01-01T00:00:00Z")).isEqualTo(1);
        assertThat(count()).isEqualTo(2);
    }

    @Test
    void purgeKeepsKeyWhoseOnlyRowIsOlderThanSevenDays() {
        insert("SOL", "usd", "7", "2020-01-01T00:00:00Z", "2020-01-01T00:00:00Z");

        purgeJob.purge();

        assertThat(count()).isEqualTo(1);
    }

    // Exact-boundary row is not testable: now() moves between insert and purge. Use +-1 minute around the cutoff.
    @Test
    void purgeCutoffIsSevenDays() {
        jdbc.update("""
                INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                VALUES (now() - interval '7 days' - interval '1 minute', now() - interval '7 days' - interval '1 minute', 1, 'BTC', 'usd'),
                       (now() - interval '7 days' + interval '1 minute', now() - interval '7 days' + interval '1 minute', 2, 'BTC', 'usd'),
                       (now(), now(), 3, 'BTC', 'usd')
                """);

        purgeJob.purge();

        assertThat(jdbc.queryForList("SELECT price::int FROM price_snapshot ORDER BY price", Integer.class))
                .containsExactly(2, 3);
    }

    @Test
    void purgeKeepsNewestRowPerKeyEvenWhenOlderThanSevenDays() {
        // BTC: poller dead for 10+ days, newest row is itself older than 7 days -> must survive.
        insert("BTC", "usd", "1", "2020-01-01T00:00:00Z", "2020-01-01T00:00:00Z");
        insert("BTC", "usd", "2", "2020-01-02T00:00:00Z", "2020-01-02T00:00:00Z");
        // ETH: healthy, one old row (purged) and one fresh row (kept).
        insert("ETH", "usd", "3", "2020-01-01T00:00:00Z", "2020-01-01T00:00:00Z");
        jdbc.update("""
                INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                VALUES (now(), now(), 4, 'ETH', 'usd')
                """);

        purgeJob.purge();

        assertThat(jdbc.queryForList("SELECT price::int FROM price_snapshot ORDER BY price", Integer.class))
                .containsExactly(2, 4);
    }
}
