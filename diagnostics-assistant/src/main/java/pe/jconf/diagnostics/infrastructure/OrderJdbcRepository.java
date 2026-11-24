package pe.jconf.diagnostics.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OrderJdbcRepository {
    private final JdbcTemplate jdbc;

    public OrderJdbcRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> recordHealthAndRead(Map<String, Map<String, Object>> health, Instant observedAt) {
        try {
            // Una fila por servicio conserva el último estado observado, no un historial.
            for (var entry : health.entrySet()) {
                jdbc.update("""
                        INSERT INTO service_health_snapshots (service_name, health_state, observed_at)
                        VALUES (?, ?, ?)
                        ON CONFLICT (service_name) DO UPDATE
                        SET health_state = EXCLUDED.health_state, observed_at = EXCLUDED.observed_at
                        """, entry.getKey(), entry.getValue().get("state"), Timestamp.from(observedAt));
            }
            return read();
        } catch (Exception e) {
            return Map.of("state", "unreachable", "error", e.getClass().getSimpleName());
        }
    }

    public Map<String, Object> read() {
        try {
            // El modelo solo puede acceder a estas consultas fijas; no genera SQL.
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("state", "reachable");
            result.put("serviceHealthSnapshots", jdbc.queryForList("""
                    SELECT service_name, health_state, observed_at
                    FROM service_health_snapshots ORDER BY service_name
                    """));
            result.put("orderStatuses", jdbc.queryForList(
                    "SELECT status, count(*) AS total FROM orders GROUP BY status ORDER BY status"));
            result.put("recentOrders", jdbc.queryForList("""
                    SELECT o.id, p.name AS product, o.quantity, o.status, o.created_at
                    FROM orders o JOIN products p ON p.id = o.product_id
                    ORDER BY o.created_at DESC, o.id DESC LIMIT 10
                    """));
            // Se acota la lectura de eventos a las cinco órdenes más recientes.
            result.put("recentEvents", jdbc.queryForList("""
                    SELECT e.order_id, e.step, e.type, e.description, e.occurred_at
                    FROM order_events e
                    WHERE e.order_id IN (SELECT id FROM orders ORDER BY created_at DESC, id DESC LIMIT 5)
                    ORDER BY e.order_id DESC, e.step LIMIT 20
                    """));
            return result;
        } catch (Exception e) {
            return Map.of("state", "unreachable", "error", e.getClass().getSimpleName());
        }
    }
}
