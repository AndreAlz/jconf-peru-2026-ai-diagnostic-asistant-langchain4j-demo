package pe.jconf.orders.model;

import java.time.Instant;
import java.util.List;

public record Order(long id, String product, int quantity, String status,
                    Instant createdAt, List<OrderEvent> events) {

    public Order {
        events = List.copyOf(events);
    }
}
