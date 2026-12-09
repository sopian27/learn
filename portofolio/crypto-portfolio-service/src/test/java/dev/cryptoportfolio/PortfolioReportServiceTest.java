package dev.cryptoportfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.cryptoportfolio.dto.TransactionHistoryRow;

@SpringBootTest
@Testcontainers
class PortfolioReportServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PortfolioReportService reports;

    long portfolioId;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM portfolio_transaction");
        jdbc.update("DELETE FROM position");
        jdbc.update("DELETE FROM portfolio");
        portfolioId = jdbc.queryForObject("INSERT INTO portfolio (name) VALUES ('p') RETURNING id", Long.class);
    }

    private void tx(String symbol, String type, String qty, String price, String at) {
        jdbc.update("""
                INSERT INTO portfolio_transaction (portfolio_id, symbol, type, quantity, price, idempotency_key, created_at)
                VALUES (?, ?, ?, ?::numeric, ?::numeric, gen_random_uuid()::text, ?::timestamptz)
                """, portfolioId, symbol, type, qty, price, at);
    }

    @Test
    void runningTotalsArePerSymbolAndSignedByType() {
        tx("BTC", "BUY", "2", "100", "2026-01-01T00:00:00Z");
        tx("ETH", "BUY", "10", "5", "2026-01-02T00:00:00Z");
        tx("BTC", "SELL", "0.5", "120", "2026-01-03T00:00:00Z");
        tx("BTC", "BUY", "1", "110", "2026-01-04T00:00:00Z");

        List<TransactionHistoryRow> btc = reports.history(portfolioId, 100).stream()
                .filter(r -> r.symbol().equals("BTC")).toList();

        // Newest first; ETH must not leak into BTC's totals.
        assertThat(btc).extracting(TransactionHistoryRow::symbolSeq).containsExactly(3L, 2L, 1L);
        assertThat(btc).extracting(TransactionHistoryRow::runningQuantity)
                .containsExactly(new BigDecimal("2.5"), new BigDecimal("1.5"), new BigDecimal("2"));
        // BUY spends cash (negative), SELL returns it: -200 + 60 - 110 = -250.
        assertThat(btc).extracting(TransactionHistoryRow::runningNetCash)
                .containsExactly(new BigDecimal("-250"), new BigDecimal("-140"), new BigDecimal("-200"));
    }

    @Test
    void limitTrimsOutputButNotTheWindowInput() {
        tx("BTC", "BUY", "1", "10", "2026-01-01T00:00:00Z");
        tx("BTC", "BUY", "1", "10", "2026-01-02T00:00:00Z");
        tx("BTC", "BUY", "1", "10", "2026-01-03T00:00:00Z");

        List<TransactionHistoryRow> rows = reports.history(portfolioId, 1);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).runningQuantity()).isEqualByComparingTo("3");
        assertThat(rows.get(0).symbolSeq()).isEqualTo(3L);
    }

    @Test
    void sameTimestampIsOrderedById() {
        tx("BTC", "BUY", "1", "10", "2026-01-01T00:00:00Z");
        tx("BTC", "BUY", "1", "10", "2026-01-01T00:00:00Z");

        List<TransactionHistoryRow> rows = reports.history(portfolioId, 100);

        assertThat(rows).extracting(TransactionHistoryRow::symbolSeq).containsExactly(2L, 1L);
        assertThat(rows.get(0).id()).isGreaterThan(rows.get(1).id());
    }

    @Test
    void unknownPortfolioIs404() {
        assertThatThrownBy(() -> reports.history(-1, 10))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
