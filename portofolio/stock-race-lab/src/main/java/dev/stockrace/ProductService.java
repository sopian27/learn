package dev.stockrace;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductService {

    // shortcut: retries immediately with no backoff, add jittered backoff if hot rows exhaust the attempts
    private static final int MAX_ATTEMPTS = 20;
    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository repository;
    private final TransactionTemplate transaction;
    private final JdbcTemplate jdbc;
    private final AtomicLong retries = new AtomicLong();

    public ProductService(ProductRepository repository, PlatformTransactionManager transactionManager,
            JdbcTemplate jdbc) {
        this.repository = repository;
        this.transaction = new TransactionTemplate(transactionManager);
        this.jdbc = jdbc;
    }

    public Product create(Long id, Integer stock) {
        if (id == null || stock == null || stock < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id and stock >= 0 are required");
        }
        try {
            return repository.save(new Product(id, stock));
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "product already exists", e);
        }
    }


    public Product purchaseOptimisticProduct(long id, String key, Integer quantity) {
        return purchase(id, key, quantity, this::decreaseOnce);
    }

    public Product purchasePessimisticProduct(Long id, String key, Integer quantity) {
        return purchase(id, key, quantity, this::decreasePessimistic);
    }

    public Product purchaseAtomicProduct(long id, String key, Integer quantity) {
        return purchase(id, key, quantity, this::decreaseAtomic);
    }

    // Not @Transactional: each attempt needs a new transaction to see the committed version.
    private Product purchase(long id, String key, Integer quantity, BiFunction<Long, Integer, Product> decrease) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity > 0 is required");
        }
        if (key == null || key.isBlank() || key.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must be 1-100 characters");
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.execute(status -> purchaseOnce(id, key, quantity, decrease));
            } catch (OptimisticLockingFailureException e) {
                if (attempt == MAX_ATTEMPTS) {
                    log.warn("optimistic retries exhausted: productId={} attempts={}", id, attempt);
                    throw e;
                }
                retries.incrementAndGet();
            } catch (DuplicateKeyException e) {
                // A concurrent request with the same key committed first; the next attempt replays it.
                if (attempt == MAX_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    // The key row is inserted before stock changes: a concurrent request with the same key blocks on the
    // primary key instead of failing the stock check against the winner's result.
    private Product purchaseOnce(long id, String key, int quantity, BiFunction<Long, Integer, Product> decrease) {
        var existing = jdbc.query(
                "SELECT quantity, stock_after FROM purchase WHERE product_id = ? AND idempotency_key = ?",
                (rs, row) -> new int[] { rs.getInt(1), rs.getInt(2) }, id, key);
        if (!existing.isEmpty()) {
            if (existing.get(0)[0] != quantity) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Idempotency-Key already used with a different quantity");
            }
            return new Product(id, existing.get(0)[1]);
        }
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "product not found");
        }
        jdbc.update("INSERT INTO purchase (product_id, idempotency_key, quantity) VALUES (?, ?, ?)", id, key, quantity);
        Product product = decrease.apply(id, quantity);
        jdbc.update("UPDATE purchase SET stock_after = ? WHERE product_id = ? AND idempotency_key = ?",
                product.getStock(), id, key);
        return product;
    }

    private Product decreaseOnce(long id, int quantity) {
        Product product = get(id);
        if (product.getStock() < quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient stock");
        }
        product.decreaseStock(quantity);
        return product;
    }

    private Product decreasePessimistic(long id, int quantity) {
        var product = repository
                .findByIdWithLock(id)
                .orElseThrow(() ->
                         new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "product not found"));
        if (product.getStock() < quantity) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Insufficient stock");
        }
        product.decreaseStock(quantity);
        return product;
    }

    private Product decreaseAtomic(long id, int quantity) {
        if (repository.decreaseStockIfEnough(id, quantity) == 0) {
            get(id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient stock");
        }
        return get(id);
    }

    long retryCount() {
        return retries.get();
    }

    public Product get(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "product not found"));
    }
}
