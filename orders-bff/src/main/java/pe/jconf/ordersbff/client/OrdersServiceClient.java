package pe.jconf.ordersbff.client;

import java.util.List;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class OrdersServiceClient {

    private final RestClient restClient;

    public OrdersServiceClient(RestClient.Builder builder,
                               @Value("${orders.service.base-url}") String baseUrl) {
        // El builder de Spring Boot añade la propagación del contexto de trazas.
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public OrdersServiceOrder create(String product, int quantity) {
        return restClient.post()
                .uri("/api/orders")
                .body(new CreateOrderPayload(product, quantity))
                .retrieve()
                .body(OrdersServiceOrder.class);
    }

    public OrdersServiceOrderDetail find(long id) {
        return restClient.get()
                .uri("/api/orders/{id}", id)
                .retrieve()
                .body(OrdersServiceOrderDetail.class);
    }

    public List<OrdersServiceOrder> list() {
        return restClient.get()
                .uri("/api/orders")
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    private record CreateOrderPayload(String product, int quantity) {
    }
}
