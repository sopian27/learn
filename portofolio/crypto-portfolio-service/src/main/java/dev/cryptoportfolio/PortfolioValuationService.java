package dev.cryptoportfolio;

import java.math.BigDecimal;
import java.time.Instant;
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
        return new PortfolioValuationResponse(props.vsCurrency(), total.toPlainString(), oldest, complete, rows);
    }

    private PositionValue valueOf(PositionResponse p, Instant now) {
        return prices.latest(p.symbol())
                .map(q -> priced(p, q, now))
                .orElseGet(() -> new PositionValue(p.symbol(), p.quantity().toPlainString(), null, null, null,
                        Status.UNAVAILABLE));
    }

    private static PositionValue priced(PositionResponse p, PriceQuote q, Instant now) {
        Status status = q.status(now) == PriceQuote.Status.STALE ? Status.STALE : Status.FRESH;
        return new PositionValue(p.symbol(), p.quantity().toPlainString(), q.price().toPlainString(),
                q.priceAsOf(), p.quantity().multiply(q.price()).toPlainString(), status);
    }
}
