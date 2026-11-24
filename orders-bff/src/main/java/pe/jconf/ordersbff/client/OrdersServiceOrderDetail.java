package pe.jconf.ordersbff.client;

import java.time.Instant;
import java.util.List;

public record OrdersServiceOrderDetail(long id, String product, int quantity, String status,
                                       Instant createdAt, List<Event> events) {

    public record Event(String type, String description, Instant occurredAt) {
    }
}
