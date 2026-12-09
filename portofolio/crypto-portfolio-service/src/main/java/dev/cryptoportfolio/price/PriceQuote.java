package dev.cryptoportfolio.price;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

public record PriceQuote(String symbol, BigDecimal price, Instant priceAsOf) {

    public enum Status { FRESH, STALE }

    // ADR 0003: computed at read time from priceAsOf, never stored, so cache TTL cannot make stale data look FRESH.
    public static final Duration STALE_AFTER = Duration.ofMinutes(5);

    public Status status(Instant now) {
        return Duration.between(priceAsOf, now).compareTo(STALE_AFTER) > 0 ? Status.STALE : Status.FRESH;
    }
}
