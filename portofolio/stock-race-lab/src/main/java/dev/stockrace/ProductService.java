package dev.stockrace;

import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductService {

    // shortcut: retries immediately with no backoff, add jittered backoff if hot rows exhaust the attempts
    private static final int MAX_ATTEMPTS = 20;
    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository repository;
    private final TransactionTemplate transaction;
    private final AtomicLong retries = new AtomicLong();

    public ProductService(ProductRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transaction = new TransactionTemplate(transactionManager);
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


    // Not @Transactional: each attempt needs a new transaction to see the committed version.
    public Product purchaseOptimisticProduct(long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity > 0 is required");
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.execute(status -> decreaseOnce(id, quantity));
            } catch (OptimisticLockingFailureException e) {
                if (attempt == MAX_ATTEMPTS) {
                    log.warn("optimistic retries exhausted: productId={} attempts={}", id, attempt);
                    throw e;
                }
                retries.incrementAndGet();
            }
        }
    }

    private Product decreaseOnce(long id, int quantity) {
        Product product = get(id);
        if (product.getStock() < quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "insufficient stock");
        }
        product.decreaseStock(quantity);
        return product;
    }

    @Transactional
    public Product purchasePessimisticProduct(Long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity > 0 is required");
        }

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

    @Transactional
    public Product purchaseAtomicProduct(long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "quantity > 0 is required");
        }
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
