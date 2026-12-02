package com.example.order;

import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/orders")
class OrderController {

    record NewOrder(String item, int quantity, String address, String phone) {
    }

    private final OrderRepository repository;

    OrderController(OrderRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    List<Order> list(Principal principal) {
        return repository.findByOwner(principal.getName());
    }

    @GetMapping("/{id}")
    Order get(@PathVariable long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Order create(@RequestBody NewOrder body, Principal principal) {
        return repository.create(principal.getName(), body.item(), body.quantity(), body.address(), body.phone());
    }

    @PostMapping("/{id}/cancel")
    Order cancel(@PathVariable long id, Principal principal) {
        Order order = repository.findById(id)
                .filter(o -> o.owner().equals(principal.getName()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Order cancelled = order.withStatus("CANCELLED");
        repository.save(cancelled);
        return cancelled;
    }
}
