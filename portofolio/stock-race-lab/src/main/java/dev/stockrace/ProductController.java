package dev.stockrace;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/products")
public class ProductController {

    record CreateProductRequest(Long id, Integer stock) {
    }

    record PurchaseRequest(Integer quantity) {
    }

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Product create(@RequestBody CreateProductRequest request) {
        return service.create(request.id(), request.stock());
    }

    @PostMapping("/{id}/purchase-pessimistic")
    public Product purchase(@PathVariable long id, @RequestHeader("Idempotency-Key") String key,
            @RequestBody PurchaseRequest request) {
        return service.purchasePessimisticProduct(id, key, request.quantity());
    }

    @PostMapping("/{id}/purchase-optimistic")
    public Product purchaseOptimistic(@PathVariable long id, @RequestHeader("Idempotency-Key") String key,
            @RequestBody PurchaseRequest request) {
        return service.purchaseOptimisticProduct(id, key, request.quantity());
    }

    @PostMapping("/{id}/purchase-atomic")
    public Product purchaseAtomic(@PathVariable long id, @RequestHeader("Idempotency-Key") String key,
            @RequestBody PurchaseRequest request) {
        return service.purchaseAtomicProduct(id, key, request.quantity());
    }

    @GetMapping("/{id}")
    public Product get(@PathVariable long id) {
        return service.get(id);
    }
}
