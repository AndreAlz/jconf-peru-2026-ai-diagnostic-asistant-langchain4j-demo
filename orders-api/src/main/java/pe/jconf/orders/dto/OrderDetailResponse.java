package pe.jconf.orders.dto;

import java.time.Instant;
import java.util.List;

import pe.jconf.orders.model.Order;
import pe.jconf.orders.model.OrderEvent;

public record OrderDetailResponse(long id, String product, int quantity, String status,
                                  Instant createdAt, List<EventResponse> events) {

    public static OrderDetailResponse from(Order order) {
        return new OrderDetailResponse(order.id(), order.product(), order.quantity(),
                order.status(), order.createdAt(), order.events().stream().map(EventResponse::from).toList());
    }

    public record EventResponse(String type, String description, Instant occurredAt) {

        public static EventResponse from(OrderEvent event) {
            return new EventResponse(event.type(), event.description(), event.occurredAt());
        }
    }
}
