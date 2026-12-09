package dev.cryptoportfolio.price;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class PriceService {

    private static final Logger log = LoggerFactory.getLogger(PriceService.class);

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final PriceProperties props;
    private final Duration ttl;

    public PriceService(JdbcTemplate jdbc, StringRedisTemplate redis, PriceProperties props,
            @Value("${prices.cache-ttl}") Duration ttl) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.props = props;
        this.ttl = ttl;
    }

    /** Empty means no snapshot exists: callers must show UNAVAILABLE, never 0. */
    public Optional<PriceQuote> latest(String symbol) {
        String key = "price:" + symbol + ":" + props.vsCurrency();
        String cached = readCache(key);
        if (cached != null) {
            Optional<PriceQuote> hit = decode(symbol, cached);
            if (hit.isPresent()) {
                return hit;
            }
            log.warn("Corrupt cache value for {}, dropping and reading DB", key);
            dropCache(key);
        }
        Optional<PriceQuote> fromDb = jdbc.query("""
                SELECT price, last_updated_at FROM price_snapshot
                WHERE symbol = ? AND vs_currency = ?
                ORDER BY fetched_at DESC LIMIT 1
                """,
                (rs, i) -> new PriceQuote(symbol, rs.getBigDecimal("price"),
                        rs.getTimestamp("last_updated_at").toInstant()),
                symbol, props.vsCurrency()).stream().findFirst();
        fromDb.ifPresent(q -> writeCache(key, q));
        return fromDb;
    }

    // The cache is an optimisation: a Redis outage must degrade to DB reads, not fail the request.
    private String readCache(String key) {
        try {
            return redis.opsForValue().get(key);
        } catch (DataAccessException e) {
            log.warn("Redis read failed, falling back to DB: {}", e.getMessage());
            return null;
        }
    }

    private void writeCache(String key, PriceQuote q) {
        try {
            redis.opsForValue().set(key, q.price().toPlainString() + "|" + q.priceAsOf(), ttl);
        } catch (DataAccessException e) {
            log.warn("Redis write failed: {}", e.getMessage());
        }
    }

    private void dropCache(String key) {
        try {
            redis.delete(key);
        } catch (DataAccessException e) {
            log.warn("Redis delete failed: {}", e.getMessage());
        }
    }

    private static Optional<PriceQuote> decode(String symbol, String value) {
        int sep = value.indexOf('|');
        if (sep < 0) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PriceQuote(symbol, new BigDecimal(value.substring(0, sep)),
                    Instant.parse(value.substring(sep + 1))));
        } catch (NumberFormatException | DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
