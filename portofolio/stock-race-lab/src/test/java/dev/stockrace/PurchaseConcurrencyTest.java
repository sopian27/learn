package dev.stockrace;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class PurchaseConcurrencyTest {

    private static final int STOCK = 10;
    private static final int BUYERS = 50;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    ProductService service;

    interface Purchase {
        void accept(Long id, String key, Integer quantity);
    }

    record Result(int sold, int outOfStock, int versionConflict, int stockLeft, long retries, long millis) {
    }

    // All tests assert the same outcome on purpose: the strategies are different
    // mechanisms that must give the same business result, so each needs its own proof.
    @Test
    void pessimisticSellsEveryItemExactlyOnce() throws Exception {
        Result result = race(101, service::purchasePessimisticProduct);

        assertAll(
                () -> assertEquals(STOCK, result.sold(), "sold"),
                () -> assertEquals(0, result.stockLeft(), "stock left"),
                () -> assertEquals(0, result.versionConflict(), "version conflicts"));
    }

    @Test
    void optimisticWithRetrySellsEveryItemExactlyOnce() throws Exception {
        Result result = race(102, service::purchaseOptimisticProduct);

        assertAll(
                () -> assertEquals(STOCK, result.sold(), "sold"),
                () -> assertEquals(0, result.stockLeft(), "stock left"),
                () -> assertEquals(0, result.versionConflict(), "version conflicts"));
    }

    @Test
    void atomicUpdateSellsEveryItemExactlyOnce() throws Exception {
        Result result = race(103, service::purchaseAtomicProduct);

        assertAll(
                () -> assertEquals(STOCK, result.sold(), "sold"),
                () -> assertEquals(0, result.stockLeft(), "stock left"),
                () -> assertEquals(0, result.versionConflict(), "version conflicts"));
    }

    private Result race(long id, Purchase purchase) throws Exception {
        service.create(id, STOCK);
        long retriesBefore = service.retryCount();
        var start = new CountDownLatch(1);
        var futures = new ArrayList<Future<?>>();
        int sold = 0;
        int outOfStock = 0;
        int versionConflict = 0;
        long startedAt;

        try (var executor = Executors.newFixedThreadPool(BUYERS)) {
            for (int i = 0; i < BUYERS; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    purchase.accept(id, UUID.randomUUID().toString(), 1);
                    return null;
                }));
            }
            startedAt = System.nanoTime();
            start.countDown();

            for (Future<?> future : futures) {
                try {
                    future.get();
                    sold++;
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof OptimisticLockingFailureException) {
                        versionConflict++;
                    } else if (e.getCause() instanceof ResponseStatusException status
                            && status.getStatusCode() == HttpStatus.CONFLICT) {
                        outOfStock++;
                    } else {
                        throw e;
                    }
                }
            }
        }

        var result = new Result(sold, outOfStock, versionConflict, service.get(id).getStock(),
                service.retryCount() - retriesBefore,
                (System.nanoTime() - startedAt) / 1_000_000);
        System.out.println("product " + id + ": " + result);
        return result;
    }
}
