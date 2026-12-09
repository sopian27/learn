package dev.cryptoportfolio.price;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class PriceServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redisContainer = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    PriceService prices;

    @Autowired
    PriceProperties props;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM price_snapshot");
        Set<String> keys = redis.keys("price:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    private void snapshot(String symbol, String price, String fetchedAt, String lastUpdatedAt) {
        jdbc.update("""
                INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                VALUES (?::timestamptz, ?::timestamptz, ?::numeric, ?, 'usd')
                """, fetchedAt, lastUpdatedAt, price, symbol);
    }

    @Test
    void picksNewestSnapshotForTheSymbol() {
        snapshot("BTC", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        snapshot("BTC", "200", "2026-01-01T00:01:00Z", "2026-01-01T00:00:30Z");
        snapshot("ETH", "5", "2026-01-01T00:02:00Z", "2026-01-01T00:02:00Z");

        PriceQuote q = prices.latest("BTC").orElseThrow();

        assertThat(q.price()).isEqualByComparingTo("200");
        assertThat(q.priceAsOf()).isEqualTo(Instant.parse("2026-01-01T00:00:30Z"));
    }

    @Test
    void secondReadComesFromRedisWithTtl() {
        snapshot("BTC", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        prices.latest("BTC");

        jdbc.update("UPDATE price_snapshot SET price = 999");
        PriceQuote cached = prices.latest("BTC").orElseThrow();

        assertThat(cached.price()).isEqualByComparingTo("100");
        Long ttlSeconds = redis.getExpire("price:BTC:usd");
        assertThat(ttlSeconds).isPositive().isLessThanOrEqualTo(30);
    }

    @Test
    void statusIsComputedOnReadSoACachedOldPriceIsStillStale() {
        Instant old = Instant.now().minus(Duration.ofMinutes(10));
        snapshot("BTC", "100", old.toString(), old.toString());

        prices.latest("BTC");
        PriceQuote fromCache = prices.latest("BTC").orElseThrow();

        assertThat(fromCache.status(Instant.now())).isEqualTo(PriceQuote.Status.STALE);
        assertThat(new PriceQuote("BTC", BigDecimal.ONE, Instant.now().minusSeconds(60)).status(Instant.now()))
                .isEqualTo(PriceQuote.Status.FRESH);
    }

    @Test
    void noSnapshotIsEmptyNotZero() {
        assertThat(prices.latest("DOGE")).isEmpty();
    }

    @Test
    void corruptCacheValueIsTreatedAsMissAndRepaired() {
        snapshot("BTC", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        for (String garbage : new String[] { "sampah", "abc|2026-01-01T00:00:00Z", "100|bukan-waktu", "|", "100|" }) {
            redis.opsForValue().set("price:BTC:usd", garbage);

            PriceQuote q = prices.latest("BTC").orElseThrow();

            assertThat(q.price()).as(garbage).isEqualByComparingTo("100");
            assertThat(redis.opsForValue().get("price:BTC:usd")).as(garbage).endsWith("|2026-01-01T00:00:00Z");
        }
    }

    @Test
    void redisOutageFallsBackToDb() {
        snapshot("BTC", "100", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
        LettuceConnectionFactory dead = new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 1));
        dead.afterPropertiesSet();
        StringRedisTemplate deadRedis = new StringRedisTemplate(dead);
        PriceService degraded = new PriceService(jdbc, deadRedis, props, Duration.ofSeconds(30));

        assertThat(degraded.latest("BTC").orElseThrow().price()).isEqualByComparingTo("100");
        dead.destroy();
    }
}
