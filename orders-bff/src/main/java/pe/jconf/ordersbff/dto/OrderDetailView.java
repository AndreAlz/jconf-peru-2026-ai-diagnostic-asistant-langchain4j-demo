package pe.jconf.ordersbff.dto;

import java.time.Instant;
import java.util.List;

public record OrderDetailView(long id, String product, int quantity, String status,
                              String summary, Instant createdAt, List<EventView> events) {

    public record EventView(String type, String description, Instant occurredAt) {
    }
}
