package dev.cryptoportfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.cryptoportfolio.dto.PortfolioValuationResponse;
import dev.cryptoportfolio.dto.PortfolioValuationResponse.Status;
import dev.cryptoportfolio.dto.PositionResponse;
import dev.cryptoportfolio.price.PriceProperties;
import dev.cryptoportfolio.price.PriceQuote;
import dev.cryptoportfolio.price.PriceService;

class PortfolioValuationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private final PortfolioService portfolios = mock(PortfolioService.class);
    private final PriceService prices = mock(PriceService.class);
    private final PortfolioValuationService service = new PortfolioValuationService(portfolios, prices,
            new PriceProperties("http://x", "usd", Map.of()));

    private static PositionResponse position(String symbol, String quantity) {
        return new PositionResponse(symbol, new BigDecimal(quantity), BigDecimal.ONE);
    }

    private void price(String symbol, String price, Instant asOf) {
        when(prices.latest(symbol)).thenReturn(Optional.of(new PriceQuote(symbol, new BigDecimal(price), asOf)));
    }

    @Test
    void statusDeclarationOrderIsSeverityOrder() {
        assertThat(Status.values()).containsExactly(Status.FRESH, Status.STALE, Status.UNAVAILABLE);
        assertThat(Status.STALE).isGreaterThan(Status.FRESH);
        assertThat(Status.UNAVAILABLE).isGreaterThan(Status.STALE);
    }

    @Test
    void freshAndStalePositionsAreBothValuedAndTotalled() {
        when(portfolios.positions(1)).thenReturn(List.of(position("BTC", "2"), position("ETH", "10")));
        price("BTC", "100.5", NOW.minusSeconds(60));
        price("ETH", "3", NOW.minusSeconds(6 * 60));

        PortfolioValuationResponse r = service.valuation(1, NOW);

        assertThat(r.positions()).extracting(p -> p.status()).containsExactly(Status.FRESH, Status.STALE);
        assertThat(r.positions().get(0).value()).isEqualTo("201");
        assertThat(r.positions().get(0).price()).isEqualTo("100.5");
        assertThat(r.totalValue()).isEqualTo("231");
        assertThat(r.priceAsOf()).isEqualTo(NOW.minusSeconds(6 * 60));
        assertThat(r.priceStatus()).isEqualTo(Status.STALE);
        assertThat(r.complete()).isTrue();
    }

    @Test
    void missingPriceIsUnavailableNotZeroAndTotalIsPartial() {
        when(portfolios.positions(1)).thenReturn(List.of(position("BTC", "1"), position("DOGE", "5")));
        price("BTC", "100", NOW);
        when(prices.latest("DOGE")).thenReturn(Optional.empty());

        PortfolioValuationResponse r = service.valuation(1, NOW);

        var doge = r.positions().get(1);
        assertThat(doge.status()).isEqualTo(Status.UNAVAILABLE);
        assertThat(doge.price()).isNull();
        assertThat(doge.value()).isNull();
        assertThat(r.totalValue()).isEqualTo("100");
        assertThat(r.priceStatus()).isEqualTo(Status.UNAVAILABLE);
        assertThat(r.complete()).isFalse();
    }

    @Test
    void tinyValuesStayPlainStrings() {
        when(portfolios.positions(1)).thenReturn(List.of(position("BTC", "0.000000000000000001")));
        price("BTC", "0.000000000000000001", NOW);

        assertThat(service.valuation(1, NOW).totalValue()).isEqualTo("0.000000000000000000000000000000000001");
    }

    @Test
    void trailingZerosFromTheDatabaseScaleAreStrippedLikeHistory() {
        when(portfolios.positions(1)).thenReturn(List.of(position("BTC", "2")));
        price("BTC", "100.500000000000000000", NOW);

        PortfolioValuationResponse r = service.valuation(1, NOW);

        assertThat(r.positions().get(0).price()).isEqualTo("100.5");
        assertThat(r.totalValue()).isEqualTo("201");
    }

    @Test
    void positionsWithNoPriceAtAllGiveNullTotalNotZero() {
        when(portfolios.positions(1)).thenReturn(List.of(position("DOGE", "5")));
        when(prices.latest("DOGE")).thenReturn(Optional.empty());

        PortfolioValuationResponse r = service.valuation(1, NOW);

        assertThat(r.totalValue()).isNull();
        assertThat(r.priceStatus()).isEqualTo(Status.UNAVAILABLE);
        assertThat(r.complete()).isFalse();
        assertThat(r.priceAsOf()).isNull();
        assertThat(r.positions()).extracting(p -> p.status()).containsExactly(Status.UNAVAILABLE);
    }

    @Test
    void emptyPortfolioIsCompleteWithZeroTotal() {
        when(portfolios.positions(1)).thenReturn(List.of());

        PortfolioValuationResponse r = service.valuation(1, NOW);

        assertThat(r.totalValue()).isEqualTo("0");
        assertThat(r.priceStatus()).isEqualTo(Status.FRESH);
        assertThat(r.priceAsOf()).isNull();
        assertThat(r.complete()).isTrue();
    }
}
