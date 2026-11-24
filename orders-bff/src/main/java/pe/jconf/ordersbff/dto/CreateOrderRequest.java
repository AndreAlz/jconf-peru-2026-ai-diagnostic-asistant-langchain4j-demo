package pe.jconf.ordersbff.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record CreateOrderRequest(@NotBlank String product, @Min(1) int quantity) {
}
