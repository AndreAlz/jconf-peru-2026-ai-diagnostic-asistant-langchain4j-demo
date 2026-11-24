package pe.jconf.orders.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import pe.jconf.orders.exception.PaymentRejectedException;
import pe.jconf.orders.model.Order;
import pe.jconf.orders.model.OrderEvent;
import pe.jconf.orders.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String PAYMENT_REJECTED_PRODUCT = "MacBookM1";

    private final OrderRepository orderRepository;
    private final ObservationRegistry observationRegistry;

    public OrderService(OrderRepository orderRepository, ObservationRegistry observationRegistry) {
        this.orderRepository = orderRepository;
        this.observationRegistry = observationRegistry;
    }

    public Order create(String product, int quantity) {
        long id = orderRepository.nextId();
        Instant createdAt = Instant.now();
        List<OrderEvent> events = new ArrayList<>();
        events.add(new OrderEvent("RECEIVED", "Pedido recibido", createdAt));
        log.info("Pedido {} recibido: producto={}, cantidad={}", id, product, quantity);

        Observation.createNotStarted("inventory.reserve", observationRegistry)
                .lowCardinalityKeyValue("operation", "reserve")
                .observe(() -> {
                    events.add(new OrderEvent("INVENTORY_RESERVED", "Inventario reservado", Instant.now()));
                    log.info("Inventario reservado para el pedido {}", id);
                });

        Observation.createNotStarted("payment.authorize", observationRegistry)
                .lowCardinalityKeyValue("operation", "authorize")
                .observe(() -> {
                    if (PAYMENT_REJECTED_PRODUCT.equalsIgnoreCase(product)) {
                        log.error("Pago rechazado para el pedido {}", id);
                        throw new PaymentRejectedException(id);
                    }
                    events.add(new OrderEvent("PAYMENT_AUTHORIZED", "Pago autorizado", Instant.now()));
                    log.info("Pago autorizado para el pedido {}", id);
                });

        events.add(new OrderEvent("CONFIRMED", "Pedido confirmado", Instant.now()));
        Order order = new Order(id, product, quantity, "CONFIRMED", createdAt, events);
        order = orderRepository.save(order);
        log.info("Pedido {} confirmado", id);
        return order;
    }

    public Optional<Order> find(long id) {
        log.info("Consultando pedido {}", id);
        return orderRepository.findById(id);
    }

    public List<Order> list() {
        List<Order> orders = orderRepository.findAll();
        log.info("Listando pedidos confirmados: total={}", orders.size());
        return orders;
    }
}
