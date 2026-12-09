package dev.cryptoportfolio;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import dev.cryptoportfolio.dto.PortfolioValuationResponse;
import dev.cryptoportfolio.dto.PortfolioValuationResponse.PositionValue;
import dev.cryptoportfolio.dto.PortfolioValuationResponse.Status;
import dev.cryptoportfolio.dto.PositionResponse;
import dev.cryptoportfolio.price.PriceProperties;
import dev.cryptoportfolio.price.PriceQuote;
import dev.cryptoportfolio.price.PriceService;

@Service
public class PortfolioValuationService {

    private final PortfolioService portfolios;
    private final PriceService prices;
    private final PriceProperties props;

    public PortfolioValuationService(PortfolioService portfolios, PriceService prices, PriceProperties props) {
        this.portfolios = portfolios;
        this.prices = prices;
        this.props = props;
    }

    public PortfolioValuationResponse valuation(long portfolioId, Instant now) {
        List<PositionValue> rows = portfolios.positions(portfolioId).stream()
                .map(p -> valueOf(p, now))
                .toList();
        BigDecimal total = rows.stream()
                .filter(r -> r.value() != null)
                .map(r -> new BigDecimal(r.value()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Instant oldest = rows.stream().map(PositionValue::priceAsOf).filter(java.util.Objects::nonNull)
                .min(Instant::compareTo).orElse(null);
        boolean complete = rows.stream().noneMatch(r -> r.status() == Status.UNAVAILABLE);
        Status worst = rows.stream().map(PositionValue::status).max(Comparator.naturalOrder()).orElse(Status.FRESH);
        // "0" would pass for a real total; with positions but no price the total is unknown.
        boolean noPriced = !rows.isEmpty() && oldest == null;
        return new PortfolioValuationResponse(props.vsCurrency(), noPriced ? null : str(total), oldest, worst,
                complete, rows);
    }

    private PositionValue valueOf(PositionResponse p, Instant now) {
        return prices.latest(p.symbol())
                .map(q -> priced(p, q, now))
                .orElseGet(() -> new PositionValue(p.symbol(), str(p.quantity()), null, null, null,
                        Status.UNAVAILABLE));
    }

    private static PositionValue priced(PositionResponse p, PriceQuote q, Instant now) {
        Status status = q.status(now) == PriceQuote.Status.STALE ? Status.STALE : Status.FRESH;
        return new PositionValue(p.symbol(), str(p.quantity()), str(q.price()),
                q.priceAsOf(), str(p.quantity().multiply(q.price())), status);
    }

    // Same number format as /report/history, so a client comparing strings across endpoints sees one rule.
    private static String str(BigDecimal v) {
        return PortfolioReportService.plain(v).toPlainString();
    }
}
