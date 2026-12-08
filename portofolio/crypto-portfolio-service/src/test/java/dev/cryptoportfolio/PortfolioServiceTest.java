package dev.cryptoportfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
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

import dev.cryptoportfolio.constant.TransactionType;
import dev.cryptoportfolio.dto.CreatePortfolioRequest;
import dev.cryptoportfolio.dto.TransactionRequest;
import dev.cryptoportfolio.dto.TransactionResponse;
import jakarta.validation.Validator;

@SpringBootTest
@Testcontainers
class PortfolioServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    PortfolioService service;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    Validator validator;

    long portfolioId;

    @BeforeEach
    void createPortfolio() {
        portfolioId = service.create(new CreatePortfolioRequest("test")).id();
    }

    @RepeatedTest(10)
    void concurrentFirstBuysShareOnePosition() throws Exception {
        concurrently(() -> record(key(), TransactionType.BUY, "1"), () -> record(key(), TransactionType.BUY, "2"));

        assertThat(service.positions(portfolioId)).singleElement()
                .satisfies(p -> assertThat(p.quantity()).isEqualByComparingTo("3"));
        assertThat(transactionCount()).isEqualTo(2);
    }

    @Test
    void sameKeyInSequenceRecordsOnce() {
        String key = key();
        TransactionResponse first = record(key, TransactionType.BUY, "1");

        assertThat(record(key, TransactionType.BUY, "1.0")).isEqualTo(first);
        assertThat(transactionCount()).isEqualTo(1);
    }

    @RepeatedTest(10)
    void sameKeyConcurrentlyRecordsOnce() throws Exception {
        String key = key();
        var results = concurrently(() -> record(key, TransactionType.BUY, "1"),
                () -> record(key, TransactionType.BUY, "1"));

        assertThat(results.get(0).get()).isEqualTo(results.get(1).get());
        assertThat(transactionCount()).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentBodyIsRejected() {
        String key = key();
        record(key, TransactionType.BUY, "1");

        assertThatThrownBy(() -> record(key, TransactionType.BUY, "2"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
    }

    @Test
    void nineteenthDecimalIsRejected() {
        var request = new TransactionRequest("BTC", TransactionType.BUY,
                new BigDecimal("0.0000000000000000001"), BigDecimal.ONE);

        assertThat(validator.validate(request)).isNotEmpty();
    }

    @RepeatedTest(10)
    void onlyOneOfTwoOversizedSellsSucceeds() throws Exception {
        record(key(), TransactionType.BUY, "10");

        var results = concurrently(() -> record(key(), TransactionType.SELL, "7"),
                () -> record(key(), TransactionType.SELL, "7"));

        assertThat(results).filteredOn(r -> r.state() == Future.State.SUCCESS).hasSize(1);
        assertThat(service.positions(portfolioId)).singleElement()
                .satisfies(p -> assertThat(p.quantity()).isEqualByComparingTo("3"));
        assertThat(transactionCount()).isEqualTo(2);
    }

    @Test
    void sellRemovesProportionalCostAndEndsAtZero() {
        record(key(), TransactionType.BUY, "3");

        record(key(), TransactionType.SELL, "1");
        assertThat(service.positions(portfolioId).getFirst().totalCost()).isEqualByComparingTo("200");

        record(key(), TransactionType.SELL, "2");
        assertThat(service.positions(portfolioId).getFirst().totalCost()).isEqualByComparingTo("0");
    }

    private TransactionResponse record(String key, TransactionType type, String quantity) {
        return service.record(portfolioId, key,
                new TransactionRequest("BTC", type, new BigDecimal(quantity), new BigDecimal("100")));
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private int transactionCount() {
        return jdbc.queryForObject("SELECT count(*) FROM portfolio_transaction WHERE portfolio_id = ?",
                Integer.class, portfolioId);
    }

    @SafeVarargs
    private static <T> List<Future<T>> concurrently(Supplier<T>... calls) throws Exception {
        var barrier = new CyclicBarrier(calls.length);
        // close() waits for both calls to finish
        try (var pool = Executors.newFixedThreadPool(calls.length)) {
            return List.of(calls).stream().map(call -> pool.submit(() -> {
                barrier.await();
                return call.get();
            })).toList();
        }
    }
}
