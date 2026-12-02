package com.example.order;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

@Repository
class OrderRepository {

    private final Map<Long, Order> orders = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();

    OrderRepository() {
        create("alice", "Keyboard", 1, "Jl. Melati 1", "0800-0000-0001");
        create("bob", "Monitor", 2, "Jl. Kenanga 2", "0800-0000-0002");
    }

    Order create(String owner, String item, int quantity, String address, String phone) {
        long id = ids.incrementAndGet();
        Order order = new Order(id, owner, item, quantity, address, phone, "NEW");
        orders.put(id, order);
        return order;
    }

    Optional<Order> findById(long id) {
        return Optional.ofNullable(orders.get(id));
    }

    List<Order> findByOwner(String owner) {
        return orders.values().stream().filter(o -> o.owner().equals(owner)).toList();
    }

    void save(Order order) {
        orders.put(order.id(), order);
    }
}
