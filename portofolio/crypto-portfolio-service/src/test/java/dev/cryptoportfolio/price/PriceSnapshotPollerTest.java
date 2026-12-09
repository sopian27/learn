package dev.cryptoportfolio.price;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

// The poller bean is off by default in tests (src/test/resources/application.properties). Most tests build it by hand;
// the injected, proxied bean is enabled here only for the ShedLock test, with its cron pushed to Jan 1 so it never fires on its own.
@SpringBootTest(properties = {"prices.poller.enabled=true", "prices.poller.cron=0 0 0 1 1 *"})
@Testcontainers
class PriceSnapshotPollerTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    static final HttpServer server = startServer();
    static volatile int status = 200;
    static volatile long delayMs = 0;
    static volatile String body = "{}";
    static final AtomicInteger requests = new AtomicInteger();

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("prices.base-url", () -> "http://localhost:" + server.getAddress().getPort());
    }

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PriceProperties props;

    @Autowired
    PriceSnapshotPoller proxiedPoller;
    @Autowired
    io.micrometer.core.instrument.MeterRegistry meters;

    PriceSnapshotPoller poller;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM price_snapshot");
        status = 200;
        delayMs = 0;
        requests.set(0);
        jdbc.update("DELETE FROM shedlock");
        poller = new PriceSnapshotPoller(jdbc, props);
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    private static HttpServer startServer() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            s.createContext("/simple/price", ex -> {
                requests.incrementAndGet();
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                byte[] out = body.getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(status, status == 200 ? out.length : -1);
                if (status == 200) {
                    ex.getResponseBody().write(out);
                }
                ex.close();
            });
            s.start();
            return s;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private long dbNowEpoch() {
        return jdbc.queryForObject("SELECT extract(epoch FROM now())::bigint", Long.class);
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM price_snapshot", Integer.class);
    }

    @Test
    void ageGaugeIsNaNWithoutSnapshotsAndTracksTheNewestFetchedAt() {
        double empty = meters.get(PriceSnapshotAgeGauge.NAME).gauge().value();
        assertThat(empty).isNaN();

        jdbc.update("INSERT INTO price_snapshot (fetched_at, symbol, vs_currency, price, last_updated_at) "
                + "VALUES (now() - interval '100 seconds', 'BTC', 'usd', 1, now() - interval '100 seconds')");
        assertThat(meters.get(PriceSnapshotAgeGauge.NAME).gauge().value()).isBetween(100.0, 110.0);
    }

    @Test
    void storesBothCoinsWithOneSharedFetchedAtAndExactPrice() {
        long now = dbNowEpoch();
        body = "{\"bitcoin\":{\"usd\":47603.164110838961,\"last_updated_at\":" + (now - 30)
                + "},\"ethereum\":{\"usd\":1420.5,\"last_updated_at\":" + (now - 10) + "}}";

        assertThat(poller.pollOnce()).isEqualTo(new PriceSnapshotPoller.CycleResult(PriceSnapshotPoller.Outcome.OK, 2));

        assertThat(jdbc.queryForObject("SELECT count(DISTINCT fetched_at) FROM price_snapshot", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT price FROM price_snapshot WHERE symbol = 'BTC'", BigDecimal.class))
                .isEqualByComparingTo("47603.164110838961");
        assertThat(jdbc.queryForObject("SELECT vs_currency FROM price_snapshot WHERE symbol = 'ETH'", String.class))
                .isEqualTo("usd");
    }

    @Test
    void secondCycleAddsNewRowsBecauseFetchedAtDiffers() {
        long now = dbNowEpoch();
        body = "{\"bitcoin\":{\"usd\":1,\"last_updated_at\":" + now + "},\"ethereum\":{\"usd\":2,\"last_updated_at\":" + now + "}}";
        poller.pollOnce();
        poller.pollOnce();
        assertThat(count()).isEqualTo(4);
    }

    @Test
    void badCoinIsRejectedAndTheRestOfTheBatchStillLands() {
        long now = dbNowEpoch();
        body = "{\"bitcoin\":{\"usd\":47000},\"ethereum\":{\"usd\":1400,\"last_updated_at\":" + now + "}}";

        assertThat(poller.pollOnce()).isEqualTo(new PriceSnapshotPoller.CycleResult(PriceSnapshotPoller.Outcome.OK, 1));
        assertThat(jdbc.queryForList("SELECT symbol FROM price_snapshot", String.class)).containsExactly("ETH");
    }

    @Test
    void hugeEpochCoinDoesNotAbortTheBatch() {
        long now = dbNowEpoch();
        body = "{\"bitcoin\":{\"usd\":1,\"last_updated_at\":1e30},\"ethereum\":{\"usd\":1400,\"last_updated_at\":" + now + "}}";

        assertThat(poller.pollOnce()).isEqualTo(new PriceSnapshotPoller.CycleResult(PriceSnapshotPoller.Outcome.OK, 1));
        assertThat(jdbc.queryForList("SELECT symbol FROM price_snapshot", String.class)).containsExactly("ETH");
    }

    @Test
    void retriesOnceThenKeepsPreviousSnapshotWhenProviderStaysDown() {
        jdbc.update("""
                INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                VALUES (now() - interval '5 minutes', now() - interval '5 minutes', 99, 'BTC', 'usd')
                """);
        status = 500;

        assertThat(poller.pollOnce()).isEqualTo(new PriceSnapshotPoller.CycleResult(PriceSnapshotPoller.Outcome.PROVIDER_DOWN, 0));
        assertThat(requests.get()).isEqualTo(2);
        assertThat(count()).isEqualTo(1);
    }

    // One constant drives both sides: the poller validator and the V2 CHECK must agree on the 1-minute bound.
    @Test
    void pollerAndDatabaseAgreeOnTheFutureSkewBoundary() {
        OffsetDateTime fetchedAt = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        long limit = fetchedAt.toEpochSecond() + PriceSnapshotPoller.MAX_FUTURE_SKEW.toSeconds();

        for (long epoch : List.of(limit, limit + 1)) {
            boolean pollerAccepts = PriceSnapshotPoller.reject(BigDecimal.ONE, BigDecimal.valueOf(epoch), fetchedAt).isEmpty();
            Runnable insert = () -> jdbc.update("""
                    INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                    VALUES (?, to_timestamp(?), 1, 'BTC', 'usd')
                    """, fetchedAt, epoch);
            if (pollerAccepts) {
                insert.run();
            } else {
                assertThatThrownBy(insert::run)
                        .isInstanceOf(DataIntegrityViolationException.class)
                        .hasMessageContaining("chk_price_snapshot_last_updated_not_future");
            }
            assertThat(pollerAccepts).isEqualTo(epoch == limit);
        }
        assertThat(count()).isEqualTo(1);
        assertThat(PriceSnapshotPoller.MAX_FUTURE_SKEW).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    void rejectsNonPositivePriceAndNonIntegerOrZeroEpoch() {
        OffsetDateTime t = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        long e = t.toEpochSecond();
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ZERO, BigDecimal.valueOf(e), t)).contains("price <= 0");
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ONE, null, t)).contains("last_updated_at missing");
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ONE, BigDecimal.ZERO, t)).contains("last_updated_at is not positive epoch seconds");
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ONE, new BigDecimal(e + ".5"), t)).contains("last_updated_at is not positive epoch seconds");
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ONE, new BigDecimal(e + ".0"), t)).isEmpty();
    }

    @Test
    void hugeEpochIsRejectedInsteadOfThrowing() {
        OffsetDateTime t = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ONE, new BigDecimal("1e30"), t)).isPresent();
        assertThat(PriceSnapshotPoller.reject(BigDecimal.ONE, BigDecimal.valueOf(Long.MAX_VALUE), t)).isPresent();
    }

    @Test
    void hangingProviderIsCutOffByTheTimeoutAndCountsAsDown() {
        delayMs = 3000;
        long start = System.nanoTime();

        var result = poller.pollOnce();

        assertThat(result.outcome()).isEqualTo(PriceSnapshotPoller.Outcome.PROVIDER_DOWN);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(7));
        assertThat(requests.get()).isEqualTo(2);
    }

    @Test
    void allCoinsRejectedIsDistinguishableFromProviderDown() {
        body = "{\"bitcoin\":{\"usd\":-1},\"ethereum\":{}}";

        assertThat(poller.pollOnce()).isEqualTo(new PriceSnapshotPoller.CycleResult(PriceSnapshotPoller.Outcome.ALL_REJECTED, 0));
        assertThat(count()).isZero();
    }

    // Goes through the Spring proxy, so a broken @EnableSchedulerLock or LockProvider wiring fails here.
    @Test
    void shedLockHoldsBackASecondPollWithinLockAtLeastFor() {
        long now = dbNowEpoch();
        body = "{\"bitcoin\":{\"usd\":1,\"last_updated_at\":" + now + "},\"ethereum\":{\"usd\":2,\"last_updated_at\":" + now + "}}";

        proxiedPoller.poll();
        proxiedPoller.poll();

        assertThat(requests.get()).isEqualTo(1);
        assertThat(count()).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT lock_until > (now() AT TIME ZONE 'UTC') + interval '20 seconds' FROM shedlock WHERE name = 'priceSnapshotPoll'",
                Boolean.class)).isTrue();
    }
}
