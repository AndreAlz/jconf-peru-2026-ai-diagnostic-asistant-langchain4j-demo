package pe.jconf.ordersbff.dto;

import java.time.Instant;

public record OrderView(long id, String product, int quantity, String status,
                        String summary, Instant createdAt) {
}
