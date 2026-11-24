package pe.jconf.ordersbff.client;

import java.time.Instant;

public record OrdersServiceOrder(long id, String product, int quantity, String status, Instant createdAt) {
}
