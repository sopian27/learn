package dev.stockrace;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class IdempotentPurchaseTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    MockMvc mvc;

    // Product ids are unique per test and strategy because the container is shared by every test in this class.
    @ParameterizedTest
    @CsvSource({ "pessimistic, 300", "optimistic, 310", "atomic, 320" })
    void sameKeySequentiallyBuysOnce(String strategy, long id) throws Exception {
        create(id, 10);
        purchase(strategy, id, "k1", 2).andExpect(status().isOk())
                .andExpect(content().json("{\"id\":%d,\"stock\":8}".formatted(id), true));
        purchase(strategy, id, "k1", 2).andExpect(status().isOk())
                .andExpect(content().json("{\"id\":%d,\"stock\":8}".formatted(id), true));
        assertStock(id, 8);
    }

    @ParameterizedTest
    @CsvSource({ "pessimistic, 301", "optimistic, 311", "atomic, 321" })
    void sameKeyInParallelBuysOnce(String strategy, long id) throws Exception {
        create(id, 10);
        var start = new CountDownLatch(1);
        var statuses = new ArrayList<Future<ResultActions>>();
        try (var executor = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) {
                statuses.add(executor.submit(() -> {
                    start.await();
                    return purchase(strategy, id, "same", 2);
                }));
            }
            start.countDown();
        }
        for (var future : statuses) {
            future.get().andExpect(status().isOk())
                    .andExpect(content().json("{\"id\":%d,\"stock\":8}".formatted(id), true));
        }
        assertStock(id, 8);
    }

    @ParameterizedTest
    @CsvSource({ "pessimistic, 302", "optimistic, 312", "atomic, 322" })
    void sameKeyWithDifferentQuantityIsRejected(String strategy, long id) throws Exception {
        create(id, 10);
        purchase(strategy, id, "k1", 2).andExpect(status().isOk());
        purchase(strategy, id, "k1", 3).andExpect(status().isUnprocessableEntity());
        assertStock(id, 8);
    }

    @ParameterizedTest
    @CsvSource({ "pessimistic, 303", "optimistic, 313", "atomic, 323" })
    void replayReturnsStockOfTheFirstPurchase(String strategy, long id) throws Exception {
        create(id, 10);
        purchase(strategy, id, "first", 2).andExpect(status().isOk());
        purchase(strategy, id, "second", 1).andExpect(status().isOk());
        purchase(strategy, id, "first", 2).andExpect(status().isOk())
                .andExpect(content().json("{\"id\":%d,\"stock\":8}".formatted(id), true));
        assertStock(id, 7);
    }

    @ParameterizedTest
    @CsvSource({ "pessimistic, 304", "optimistic, 314", "atomic, 324" })
    void rejectedPurchaseDoesNotConsumeTheKey(String strategy, long id) throws Exception {
        create(id, 1);
        purchase(strategy, id, "k1", 5).andExpect(status().isConflict());
        purchase(strategy, id, "k1", 1).andExpect(status().isOk());
        assertStock(id, 0);
    }

    @ParameterizedTest
    @CsvSource({ "pessimistic, 305", "optimistic, 315", "atomic, 325" })
    void missingBlankOrTooLongKeyIsRejected(String strategy, long id) throws Exception {
        create(id, 10);
        mvc.perform(post("/products/{id}/purchase-" + strategy, id)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isBadRequest());
        purchase(strategy, id, " ", 1).andExpect(status().isBadRequest());
        purchase(strategy, id, "x".repeat(101), 1).andExpect(status().isBadRequest());
        assertStock(id, 10);
    }

    private ResultActions purchase(String strategy, long id, String key, int quantity) throws Exception {
        return mvc.perform(post("/products/{id}/purchase-" + strategy, id)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":%d}".formatted(quantity)));
    }

    private void create(long id, int stock) throws Exception {
        mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":%d,\"stock\":%d}".formatted(id, stock))).andExpect(status().isCreated());
    }

    private void assertStock(long id, int expected) throws Exception {
        mvc.perform(get("/products/{id}", id))
                .andExpect(content().json("{\"id\":%d,\"stock\":%d}".formatted(id, expected), true));
    }
}
