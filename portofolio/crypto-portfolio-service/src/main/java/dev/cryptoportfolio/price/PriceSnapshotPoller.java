package dev.cryptoportfolio.price;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// ADR 0003. Per-cycle rules: one fetched_at for the whole cycle (all coins and retries), inserts use ON CONFLICT DO NOTHING.
@Component
@ConditionalOnProperty(name = "prices.poller.enabled", havingValue = "true", matchIfMissing = true)
public class PriceSnapshotPoller {

    private static final Logger log = LoggerFactory.getLogger(PriceSnapshotPoller.class);

    // Single source for the 1-minute bound; chk_price_snapshot_last_updated_not_future in V2 must say the same.
    static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(1);
    private static final int ATTEMPTS = 2;
    private static final long BACKOFF_MS = 500;

    private static final ParameterizedTypeReference<Map<String, Map<String, BigDecimal>>> BODY =
            new ParameterizedTypeReference<>() {};

    private final JdbcTemplate jdbc;
    private final PriceProperties props;
    private final RestClient http;

    public PriceSnapshotPoller(JdbcTemplate jdbc, PriceProperties props) {
        this.jdbc = jdbc;
        this.props = props;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.http = RestClient.builder().baseUrl(props.baseUrl()).requestFactory(factory).build();
    }

    // Lock numbers are estimates until CoinGecko latency is measured (ADR 0003, Accepted criterion 4).
    // Cron is a property only so a test can push it out of the way; production uses the default.
    @Scheduled(cron = "${prices.poller.cron:0 * * * * *}")
    @SchedulerLock(name = "priceSnapshotPoll", lockAtMostFor = "PT55S", lockAtLeastFor = "PT30S")
    public void poll() {
        pollOnce();
    }

    enum Outcome { OK, PROVIDER_DOWN, ALL_REJECTED }

    /** inserted can be 0 with OK: every coin valid but the rows already existed. */
    record CycleResult(Outcome outcome, int inserted) {}

    /** One poll cycle. A failed fetch keeps the previous snapshot. */
    CycleResult pollOnce() {
        // DB clock, not JVM: the CHECK compares against fetched_at, and a lagging host clock could make valid rows fail it.
        OffsetDateTime fetchedAt = jdbc.queryForObject("SELECT now()", OffsetDateTime.class);
        Map<String, Map<String, BigDecimal>> body = fetch();
        if (body == null) {
            log.error("Price poll failed: provider down after {} attempts, previous snapshot kept", ATTEMPTS);
            return new CycleResult(Outcome.PROVIDER_DOWN, 0);
        }
        int inserted = 0;
        int valid = 0;
        for (var coin : props.coins().entrySet()) {
            Map<String, BigDecimal> entry = body.get(coin.getKey());
            BigDecimal price = entry == null ? null : entry.get(props.vsCurrency());
            BigDecimal updated = entry == null ? null : entry.get("last_updated_at");
            Optional<String> rejection = reject(price, updated, fetchedAt);
            if (rejection.isPresent()) {
                log.warn("Rejected {}: {}", coin.getKey(), rejection.get());
                continue;
            }
            valid++;
            inserted += jdbc.update("""
                    INSERT INTO price_snapshot (fetched_at, last_updated_at, price, symbol, vs_currency)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT DO NOTHING
                    """, fetchedAt,
                    OffsetDateTime.ofInstant(Instant.ofEpochSecond(updated.longValueExact()), ZoneOffset.UTC),
                    price, coin.getValue(), props.vsCurrency());
        }
        if (valid == 0) {
            log.error("Price poll failed: every coin rejected, previous snapshot kept");
            return new CycleResult(Outcome.ALL_REJECTED, 0);
        }
        return new CycleResult(Outcome.OK, inserted);
    }

    static Optional<String> reject(BigDecimal price, BigDecimal lastUpdatedEpoch, OffsetDateTime fetchedAt) {
        if (price == null) {
            return Optional.of("price missing");
        }
        if (price.signum() <= 0) {
            return Optional.of("price <= 0");
        }
        if (lastUpdatedEpoch == null) {
            return Optional.of("last_updated_at missing");
        }
        if (lastUpdatedEpoch.signum() <= 0 || lastUpdatedEpoch.stripTrailingZeros().scale() > 0) {
            return Optional.of("last_updated_at is not positive epoch seconds");
        }
        // Bound check precedes longValueExact(): a huge value like 1e30 would throw and abort the whole cycle.
        long limit = fetchedAt.toEpochSecond() + MAX_FUTURE_SKEW.toSeconds();
        if (lastUpdatedEpoch.compareTo(BigDecimal.valueOf(limit)) > 0) {
            return Optional.of("last_updated_at is more than " + MAX_FUTURE_SKEW + " ahead of fetched_at");
        }
        return Optional.empty();
    }

    private Map<String, Map<String, BigDecimal>> fetch() {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                return http.get()
                        .uri(u -> u.path("/simple/price")
                                .queryParam("ids", String.join(",", props.coins().keySet()))
                                .queryParam("vs_currencies", props.vsCurrency())
                                .queryParam("include_last_updated_at", true)
                                .queryParam("precision", "full")
                                .build())
                        .retrieve()
                        .body(BODY);
            } catch (RestClientException e) {
                log.warn("CoinGecko fetch attempt {}/{} failed: {}", attempt, ATTEMPTS, e.getMessage());
                if (attempt < ATTEMPTS && !sleepBackoff()) {
                    return null;
                }
            }
        }
        return null;
    }

    private static boolean sleepBackoff() {
        try {
            Thread.sleep(BACKOFF_MS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
