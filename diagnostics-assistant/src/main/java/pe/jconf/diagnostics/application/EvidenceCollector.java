package pe.jconf.diagnostics.application;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import pe.jconf.diagnostics.infrastructure.HealthClient;
import pe.jconf.diagnostics.infrastructure.LokiClient;
import pe.jconf.diagnostics.infrastructure.OrderJdbcRepository;

@Service
public class EvidenceCollector {
    private final HealthClient healthClient;
    private final OrderJdbcRepository orders;
    private final LokiClient loki;

    public EvidenceCollector(HealthClient healthClient, OrderJdbcRepository orders, LokiClient loki) {
        this.healthClient = healthClient;
        this.orders = orders;
        this.loki = loki;
    }

    public Map<String, Object> collect(int lookbackMinutes) {
        // Una sola referencia temporal mantiene alineadas la medición de salud,
        // su registro en PostgreSQL y las ventanas de consulta de Loki.
        Instant now = Instant.now();
        var health = healthClient.checkAll();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("collectedAt", now.toString());
        result.put("lookbackMinutes", lookbackMinutes);
        result.put("health", health);
        // Registrar el estado permite comparar el health actual con los últimos
        // datos persistidos; los errores de una fuente se devuelven como estado.
        result.put("database", orders.recordHealthAndRead(health, now));
        result.put("logs", Map.of(
                "orders-bff", loki.search("orders-bff", now.minus(Duration.ofMinutes(lookbackMinutes)), now),
                "orders-service", loki.search("orders-service", now.minus(Duration.ofMinutes(lookbackMinutes)), now)
        ));
        return result;
    }
}
