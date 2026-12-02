package com.example.order;

record Order(long id, String owner, String item, int quantity, String address, String phone, String status) {

    Order withStatus(String newStatus) {
        return new Order(id, owner, item, quantity, address, phone, newStatus);
    }
}
