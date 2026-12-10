package dev.stockrace;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProductApiTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    MockMvc mvc;

    @Test
    void createsReadsAndRejects() throws Exception {
        create("{\"id\":1,\"stock\":10}").andExpect(status().isCreated());
        create("{\"id\":1,\"stock\":99}").andExpect(status().isConflict());
        create("{\"id\":2,\"stock\":-1}").andExpect(status().isBadRequest());
        create("{\"id\":2}").andExpect(status().isBadRequest());

        mvc.perform(get("/products/1")).andExpect(content().json("{\"id\":1,\"stock\":10}", true));
        mvc.perform(get("/products/2")).andExpect(status().isNotFound());
    }

    @Test
    void purchaseDecreasesStock() throws Exception {
        create("{\"id\":3,\"stock\":5}").andExpect(status().isCreated());

        purchaseOptimistic(3, "{\"quantity\":2}").andExpect(status().isOk());
        purchaseOptimistic(3, "{\"quantity\":4}").andExpect(status().isConflict());
        purchaseOptimistic(3, "{\"quantity\":0}").andExpect(status().isBadRequest());
        purchaseOptimistic(3, "{\"quantity\":-1}").andExpect(status().isBadRequest());
        purchaseOptimistic(3, "{}").andExpect(status().isBadRequest());
        purchaseOptimistic(99, "{\"quantity\":1}").andExpect(status().isNotFound());

        purchasePessimistic(3, "{\"quantity\":2}").andExpect(status().isOk());
        purchasePessimistic(3, "{\"quantity\":4}").andExpect(status().isConflict());
        purchasePessimistic(3, "{\"quantity\":0}").andExpect(status().isBadRequest());
        purchasePessimistic(3, "{\"quantity\":-1}").andExpect(status().isBadRequest());
        purchasePessimistic(3, "{}").andExpect(status().isBadRequest());
        purchasePessimistic(99, "{\"quantity\":1}").andExpect(status().isNotFound());

        purchase("atomic", 3, "{\"quantity\":4}").andExpect(status().isConflict());
        purchase("atomic", 3, "{\"quantity\":0}").andExpect(status().isBadRequest());
        purchase("atomic", 3, "{}").andExpect(status().isBadRequest());
        purchase("atomic", 99, "{\"quantity\":1}").andExpect(status().isNotFound());
        purchase("atomic", 3, "{\"quantity\":1}").andExpect(status().isOk())
                .andExpect(content().json("{\"id\":3,\"stock\":0}", true));

        mvc.perform(get("/products/3")).andExpect(content().json("{\"id\":3,\"stock\":0}", true));
    }

    @ParameterizedTest
    @CsvSource({ "201, pessimistic", "202, optimistic", "203, atomic" })
    void parallelPurchasesNeverOversell(long id, String strategy) throws Exception {
        create("{\"id\":%d,\"stock\":10}".formatted(id)).andExpect(status().isCreated());
        var start = new CountDownLatch(1);
        var statuses = new ArrayList<Future<Integer>>();

        try (var executor = Executors.newFixedThreadPool(50)) {
            for (int i = 0; i < 50; i++) {
                statuses.add(executor.submit(() -> {
                    start.await();
                    return mvc.perform(post("/products/{id}/purchase-" + strategy, id)
                                    .header("Idempotency-Key", UUID.randomUUID().toString())
                                    .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
        }

        var counts = new HashMap<Integer, Integer>();
        for (var future : statuses) {
            counts.merge(future.get(), 1, Integer::sum);
        }
        assertEquals(Map.of(200, 10, 409, 40), counts);
        mvc.perform(get("/products/{id}", id))
                .andExpect(content().json("{\"id\":%d,\"stock\":0}".formatted(id), true));
    }

    private ResultActions purchasePessimistic(long id, String body) throws Exception {
        return mvc.perform(post("/products/{id}/purchase-pessimistic", id).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions purchaseOptimistic(long id, String body) throws Exception {
        return mvc.perform(post("/products/{id}/purchase-optimistic", id).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions purchase(String strategy, long id, String body) throws Exception {
        return mvc.perform(post("/products/{id}/purchase-" + strategy, id).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
