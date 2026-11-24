package pe.jconf.orders.model;

import java.time.Instant;

public record OrderEvent(String type, String description, Instant occurredAt) {
}
