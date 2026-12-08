package dev.cryptoportfolio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import dev.cryptoportfolio.constant.TransactionType;
import dev.cryptoportfolio.domain.Portfolio;
import dev.cryptoportfolio.domain.PortfolioTransaction;
import dev.cryptoportfolio.domain.Position;
import dev.cryptoportfolio.dto.CreatePortfolioRequest;
import dev.cryptoportfolio.dto.PortfolioResponse;
import dev.cryptoportfolio.dto.PositionResponse;
import dev.cryptoportfolio.dto.TransactionRequest;
import dev.cryptoportfolio.dto.TransactionResponse;
import dev.cryptoportfolio.repository.PortfolioRepository;
import dev.cryptoportfolio.repository.PortfolioTransactionRepository;
import dev.cryptoportfolio.repository.PositionRepository;

@Service
public class PortfolioService {

    // shortcut: no backoff between attempts, add jitter if 409 shows up under real contention
    private static final int MAX_ATTEMPTS = 10;
    private static final int SCALE = 18;

    private final PortfolioRepository portfolios;
    private final PositionRepository positions;
    private final PortfolioTransactionRepository transactions;
    private final TransactionTemplate transactionTemplate;

    public PortfolioService(PortfolioRepository portfolios, PositionRepository positions,
            PortfolioTransactionRepository transactions, TransactionTemplate transactionTemplate) {
        this.portfolios = portfolios;
        this.positions = positions;
        this.transactions = transactions;
        this.transactionTemplate = transactionTemplate;
    }

    public PortfolioResponse create(CreatePortfolioRequest request) {
        Portfolio portfolio = portfolios.save(new Portfolio(request.name()));
        return new PortfolioResponse(portfolio.getId(), portfolio.getName());
    }

    // Not @Transactional: every attempt needs its own transaction, because a failed one is 
    // rolled back.
    public TransactionResponse record(long portfolioId, String idempotencyKey, 
        TransactionRequest request) {
        requirePortfolio(portfolioId);
        RuntimeException lastConflict = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                return transactionTemplate.execute(status -> recordOnce(portfolioId, 
                    idempotencyKey, request));
            } catch (OptimisticLockingFailureException e) {
                lastConflict = e;
            } catch (DataIntegrityViolationException e) {
                if (!isRetryable(e)) {
                    throw e;
                }
                lastConflict = e;
            }
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, 
            "Concurrent update, try again", lastConflict);
    }

    public List<PositionResponse> positions(long portfolioId) {
        requirePortfolio(portfolioId);
        return positions.findByPortfolioId(portfolioId).stream()
                .map(p -> new PositionResponse(p.getSymbol(), plain(p.getQuantity()), 
                plain(p.getTotalCost())))
                .toList();
    }

    private TransactionResponse recordOnce(long portfolioId, String idempotencyKey, 
        TransactionRequest request) {
        var existing = transactions.findByPortfolioIdAndIdempotencyKey(portfolioId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        // Insert before touching the position: a concurrent request with the same key blocks 
        // on the unique
        // index here, so it cannot fail a SELL balance check against the winner's result.
        PortfolioTransaction transaction = transactions.saveAndFlush(
            new PortfolioTransaction(portfolioId,
                request.symbol(), request.type(), request.quantity(), 
                request.price(), idempotencyKey));

        Position position = positions.findByPortfolioIdAndSymbol(portfolioId, request.symbol())
                .orElseGet(() -> new Position(portfolioId, request.symbol()));
        if (request.type() == TransactionType.BUY) {
            buy(position, request);
        } else {
            sell(position, request.quantity());
        }
        positions.save(position);
        return toResponse(transaction);
    }

    private void buy(Position position, TransactionRequest request) {
        BigDecimal cost = request.quantity().multiply(request.price())
        .setScale(SCALE, RoundingMode.HALF_UP);
        
        position.update(position.getQuantity()
        .add(request.quantity()), position.getTotalCost().add(cost));
    }

    private void sell(Position position, BigDecimal sold) {
        if (sold.compareTo(position.getQuantity()) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                 "Insufficient quantity");
        }
        BigDecimal costOut = position.getTotalCost().multiply(sold)
                .divide(position.getQuantity(), SCALE, RoundingMode.HALF_UP);
        position.update(position.getQuantity().subtract(sold),
        position.getTotalCost().subtract(costOut));
    }

    private TransactionResponse replay(PortfolioTransaction first, TransactionRequest request) {
        boolean sameBody = first.getSymbol().equals(request.symbol())
                && first.getType() == request.type()
                && first.getQuantity().compareTo(request.quantity()) == 0
                && first.getPrice().compareTo(request.price()) == 0;
        if (!sameBody) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Idempotency-Key already used with a different body");
        }
        return toResponse(first);
    }

    private void requirePortfolio(long portfolioId) {
        if (!portfolios.existsById(portfolioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Portfolio not found");
        }
    }

    // A duplicate key is retried too: the next attempt reads the winner's row and replays it.
    private static boolean isRetryable(DataIntegrityViolationException e) {
        return e.getCause() instanceof ConstraintViolationException violation
                && violation.getConstraintName() != null
                && List.of("uq_position_portfolio_symbol", "uq_transaction_portfolio_idempotency")
                        .contains(violation.getConstraintName());
    }

    private static TransactionResponse toResponse(PortfolioTransaction t) {
        return new TransactionResponse(t.getId(), t.getSymbol(), t.getType(),
                plain(t.getQuantity()), plain(t.getPrice()));
    }

    // The first response and a replay read from NUMERIC(38,18) must look the same.
    private static BigDecimal plain(BigDecimal value) {
        return value.stripTrailingZeros();
    }
}
