package pe.jconf.orders.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pe.jconf.orders.model.Order;
import pe.jconf.orders.model.OrderEvent;
import pe.jconf.orders.model.Product;

@Repository
public class OrderRepository {

    private static final String ORDER_QUERY = """
            SELECT o.id, p.name AS product, o.quantity, o.status, o.created_at
            FROM orders o
            JOIN products p ON p.id = o.product_id
            """;

    private final JdbcClient jdbcClient;
    private final ProductRepository productRepository;

    public OrderRepository(JdbcClient jdbcClient, ProductRepository productRepository) {
        this.jdbcClient = jdbcClient;
        this.productRepository = productRepository;
    }

    public long nextId() {
        return jdbcClient.sql("SELECT nextval('order_id_seq')")
                .query(Long.class)
                .single();
    }

    @Transactional
    public Order save(Order order) {
        Product product = productRepository.findOrCreate(order.product());
        jdbcClient.sql("""
                        INSERT INTO orders (id, product_id, quantity, status, created_at)
                        VALUES (:id, :productId, :quantity, :status, :createdAt)
                        """)
                .param("id", order.id())
                .param("productId", product.id())
                .param("quantity", order.quantity())
                .param("status", order.status())
                .param("createdAt", asUtc(order.createdAt()))
                .update();

        for (int step = 0; step < order.events().size(); step++) {
            OrderEvent event = order.events().get(step);
            jdbcClient.sql("""
                            INSERT INTO order_events (order_id, step, type, description, occurred_at)
                            VALUES (:orderId, :step, :type, :description, :occurredAt)
                            """)
                    .param("orderId", order.id())
                    .param("step", step)
                    .param("type", event.type())
                    .param("description", event.description())
                    .param("occurredAt", asUtc(event.occurredAt()))
                    .update();
        }
        return new Order(order.id(), product.name(), order.quantity(), order.status(),
                order.createdAt(), order.events());
    }

    public Optional<Order> findById(long id) {
        return jdbcClient.sql(ORDER_QUERY + "WHERE o.id = :id")
                .param("id", id)
                .query(this::mapOrderRow)
                .optional()
                .map(row -> toOrder(row, findEvents(id)));
    }

    public List<Order> findAll() {
        List<OrderRow> rows = jdbcClient.sql(ORDER_QUERY + "ORDER BY o.id DESC")
                .query(this::mapOrderRow)
                .list();
        if (rows.isEmpty()) {
            return List.of();
        }

        List<Long> ids = rows.stream().map(OrderRow::id).toList();
        Map<Long, List<OrderEvent>> eventsByOrder = new HashMap<>();
        jdbcClient.sql("""
                        SELECT order_id, type, description, occurred_at
                        FROM order_events
                        WHERE order_id IN (:orderIds)
                        ORDER BY order_id, step
                        """)
                .param("orderIds", ids)
                .query((resultSet, rowNumber) -> new EventRow(
                        resultSet.getLong("order_id"), mapEvent(resultSet)))
                .list()
                .forEach(row -> eventsByOrder
                        .computeIfAbsent(row.orderId(), ignored -> new ArrayList<>())
                        .add(row.event()));
        return rows.stream()
                .map(row -> toOrder(row, eventsByOrder.getOrDefault(row.id(), List.of())))
                .toList();
    }

    private List<OrderEvent> findEvents(long orderId) {
        return jdbcClient.sql("""
                        SELECT type, description, occurred_at
                        FROM order_events
                        WHERE order_id = :orderId
                        ORDER BY step
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapEvent(resultSet))
                .list();
    }

    private OrderRow mapOrderRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new OrderRow(resultSet.getLong("id"), resultSet.getString("product"),
                resultSet.getInt("quantity"), resultSet.getString("status"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private OrderEvent mapEvent(ResultSet resultSet) throws SQLException {
        return new OrderEvent(resultSet.getString("type"), resultSet.getString("description"),
                resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant());
    }

    private Order toOrder(OrderRow row, List<OrderEvent> events) {
        return new Order(row.id(), row.product(), row.quantity(), row.status(), row.createdAt(), events);
    }

    private OffsetDateTime asUtc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private record OrderRow(long id, String product, int quantity, String status, Instant createdAt) {
    }

    private record EventRow(long orderId, OrderEvent event) {
    }
}
