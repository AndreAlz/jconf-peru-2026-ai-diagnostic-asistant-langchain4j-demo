package pe.jconf.orders.dto;

import java.time.Instant;

import pe.jconf.orders.model.Order;

public record OrderResponse(long id, String product, int quantity, String status, Instant createdAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.id(), order.product(), order.quantity(), order.status(), order.createdAt());
    }
}
