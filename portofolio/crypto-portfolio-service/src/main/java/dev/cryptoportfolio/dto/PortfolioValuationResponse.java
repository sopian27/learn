package dev.cryptoportfolio.dto;

import java.time.Instant;
import java.util.List;

/**
 * totalValue sums only positions that have a price (FRESH or STALE); complete is false when any
 * position is UNAVAILABLE, so a partial total is never mistaken for the whole portfolio.
 * priceAsOf is the oldest priceAsOf among priced positions (the total is only as fresh as its oldest
 * input), null when no position has a price. totalValue is null when positions exist but none has a
 * price. priceStatus is the worst position status (UNAVAILABLE > STALE > FRESH; FRESH when empty), so
 * a STALE input is visible without scanning positions.
 */
public record PortfolioValuationResponse(
        String vsCurrency,
        String totalValue,
        Instant priceAsOf,
        Status priceStatus,
        boolean complete,
        List<PositionValue> positions) {

    // Declaration order is the severity order: PortfolioValuationService takes max(naturalOrder()).
    public enum Status { FRESH, STALE, UNAVAILABLE }

    /** price, priceAsOf and value are null when UNAVAILABLE, never 0. */
    public record PositionValue(
            String symbol,
            String quantity,
            String price,
            Instant priceAsOf,
            String value,
            Status status) {
    }
}
