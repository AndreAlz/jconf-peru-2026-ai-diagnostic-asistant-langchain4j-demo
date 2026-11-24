package pe.jconf.ordersbff.client;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(OrdersServiceClient.class)
@TestPropertySource(properties = "orders.service.base-url=http://orders-service:8080")
class OrdersServiceClientTest {

    @Autowired
    OrdersServiceClient client;

    @Autowired
    MockRestServiceServer server;

    @Test
    void createsOrderThroughOrdersService() {
        server.expect(once(), requestTo("http://orders-service:8080/api/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"product\":\"keyboard\",\"quantity\":2}"))
                .andRespond(withSuccess("{\"id\":12,\"product\":\"keyboard\",\"quantity\":2,\"status\":\"CONFIRMED\",\"createdAt\":\"2026-11-20T10:00:00Z\"}",
                        MediaType.APPLICATION_JSON));

        OrdersServiceOrder order = client.create("keyboard", 2);

        assertEquals(12, order.id());
        assertEquals("CONFIRMED", order.status());
        assertEquals(2026, order.createdAt().atOffset(java.time.ZoneOffset.UTC).getYear());
        server.verify();
    }

    @Test
    void findsOrderThroughOrdersService() {
        server.expect(once(), requestTo("http://orders-service:8080/api/orders/12"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":12,\"product\":\"keyboard\",\"quantity\":2,\"status\":\"CONFIRMED\",\"createdAt\":\"2026-11-20T10:00:00Z\",\"events\":[{\"type\":\"RECEIVED\",\"description\":\"Pedido recibido\",\"occurredAt\":\"2026-11-20T10:00:00Z\"}]}",
                        MediaType.APPLICATION_JSON));

        OrdersServiceOrderDetail order = client.find(12);

        assertEquals("keyboard", order.product());
        assertEquals("RECEIVED", order.events().getFirst().type());
        server.verify();
    }

    @Test
    void listsOrdersThroughOrdersService() {
        server.expect(once(), requestTo("http://orders-service:8080/api/orders"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":12,\"product\":\"keyboard\",\"quantity\":2,\"status\":\"CONFIRMED\",\"createdAt\":\"2026-11-20T10:00:00Z\"}]",
                        MediaType.APPLICATION_JSON));

        var orders = client.list();

        assertEquals(1, orders.size());
        assertEquals(12, orders.getFirst().id());
        server.verify();
    }
}
