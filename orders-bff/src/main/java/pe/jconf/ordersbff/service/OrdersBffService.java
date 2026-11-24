package pe.jconf.ordersbff.service;

import java.util.List;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import pe.jconf.ordersbff.client.OrdersServiceClient;
import pe.jconf.ordersbff.client.OrdersServiceOrder;
import pe.jconf.ordersbff.client.OrdersServiceOrderDetail;
import pe.jconf.ordersbff.dto.OrderDetailView;
import pe.jconf.ordersbff.dto.OrderView;

@Service
public class OrdersBffService {

    private static final Logger log = LoggerFactory.getLogger(OrdersBffService.class);

    private final OrdersServiceClient ordersClient;
    private final ObservationRegistry observationRegistry;

    public OrdersBffService(OrdersServiceClient ordersClient, ObservationRegistry observationRegistry) {
        this.ordersClient = ordersClient;
        this.observationRegistry = observationRegistry;
    }

    public OrderView create(String product, int quantity) {
        log.info("Solicitando a orders-service un pedido: producto={}, cantidad={}", product, quantity);
        try {
            return toView(ordersClient.create(product, quantity));
        }
        catch (RestClientException exception) {
            log.error("Falló la creación del pedido en orders-service", exception);
            throw exception;
        }
    }

    public OrderDetailView find(long id) {
        log.info("Consultando el pedido {} en orders-service", id);
        try {
            OrdersServiceOrderDetail order = ordersClient.find(id);
            return Observation.createNotStarted("orders-bff.enrich-detail", observationRegistry)
                    .lowCardinalityKeyValue("operation", "enrich-detail")
                    .observe(() -> toDetailView(order));
        }
        catch (RestClientException exception) {
            log.error("Falló la consulta del pedido {} en orders-service", id, exception);
            throw exception;
        }
    }

    public List<OrderView> list() {
        log.info("Solicitando lista de pedidos a orders-service");
        try {
            List<OrdersServiceOrder> orders = ordersClient.list();
            log.info("Pedidos recibidos de orders-service: total={}", orders.size());
            return Observation.createNotStarted("orders-bff.enrich-list", observationRegistry)
                    .lowCardinalityKeyValue("operation", "enrich-list")
                    .observe(() -> orders.stream().map(this::mapView).toList());
        }
        catch (RestClientException exception) {
            log.error("Falló la lista de pedidos en orders-service", exception);
            throw exception;
        }
    }

    private OrderView toView(OrdersServiceOrder order) {
        return Observation.createNotStarted("orders-bff.enrich", observationRegistry)
                .lowCardinalityKeyValue("operation", "enrich")
                .observe(() -> {
                    log.info("Preparando la vista del pedido {}", order.id());
                    return mapView(order);
                });
    }

    private OrderView mapView(OrdersServiceOrder order) {
        return new OrderView(order.id(), order.product(), order.quantity(), order.status(),
                summary(order.quantity(), order.product()), order.createdAt());
    }

    private OrderDetailView toDetailView(OrdersServiceOrderDetail order) {
        log.info("Preparando el detalle del pedido {} con {} eventos", order.id(), order.events().size());
        List<OrderDetailView.EventView> events = order.events().stream()
                .map(event -> new OrderDetailView.EventView(event.type(), event.description(), event.occurredAt()))
                .toList();
        return new OrderDetailView(order.id(), order.product(), order.quantity(), order.status(),
                summary(order.quantity(), order.product()), order.createdAt(), events);
    }

    private String summary(int quantity, String product) {
        return quantity + " x " + product;
    }
}
