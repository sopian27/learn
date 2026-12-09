package dev.cryptoportfolio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import dev.cryptoportfolio.dto.TransactionHistoryRow;
import dev.cryptoportfolio.repository.PortfolioRepository;

@Service
public class PortfolioReportService {

    // Running totals must see the whole history of a symbol, so LIMIT sits outside the CTE: it trims
    // the output, not the window input. (created_at, id) is unique per row, so the order is deterministic.
    static final String HISTORY_SQL = """
            WITH h AS (
                SELECT id, symbol, type, quantity, price, created_at,
                       ROW_NUMBER() OVER w AS symbol_seq,
                       SUM(CASE WHEN type = 'BUY' THEN quantity ELSE -quantity END) OVER w AS running_quantity,
                       SUM(CASE WHEN type = 'BUY' THEN -quantity * price ELSE quantity * price END) OVER w AS running_net_cash
                FROM portfolio_transaction
                WHERE portfolio_id = ?
                WINDOW w AS (PARTITION BY symbol ORDER BY created_at, id
                             ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
            )
            SELECT * FROM h ORDER BY created_at DESC, id DESC LIMIT ?
            """;

    private final JdbcTemplate jdbc;
    private final PortfolioRepository portfolios;

    public PortfolioReportService(JdbcTemplate jdbc, PortfolioRepository portfolios) {
        this.jdbc = jdbc;
        this.portfolios = portfolios;
    }

    public List<TransactionHistoryRow> history(long portfolioId, int limit) {
        if (!portfolios.existsById(portfolioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Portfolio not found");
        }
        return jdbc.query(HISTORY_SQL, (rs, i) -> new TransactionHistoryRow(
                rs.getLong("id"),
                rs.getString("symbol"),
                rs.getString("type"),
                plain(rs.getBigDecimal("quantity")),
                plain(rs.getBigDecimal("price")),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getLong("symbol_seq"),
                plain(rs.getBigDecimal("running_quantity")),
                plain(rs.getBigDecimal("running_net_cash"))),
                portfolioId, limit);
    }

    // stripTrailingZeros turns 100 into 1E+2, which would be serialized as such; keep the scale at 0 or more.
    private static BigDecimal plain(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        return s.scale() < 0 ? s.setScale(0) : s;
    }
}
