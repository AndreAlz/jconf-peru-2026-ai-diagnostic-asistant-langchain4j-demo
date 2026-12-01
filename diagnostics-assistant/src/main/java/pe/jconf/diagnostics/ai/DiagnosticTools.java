package pe.jconf.diagnostics.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.Supplier;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.stereotype.Component;
import pe.jconf.diagnostics.infrastructure.HealthClient;
import pe.jconf.diagnostics.infrastructure.LokiClient;
import pe.jconf.diagnostics.infrastructure.OrderJdbcRepository;
import pe.jconf.diagnostics.infrastructure.ServiceContextRepository;

/** Consultas de solo lectura que LangChain4j ofrece al modelo como herramientas. */
@Component
public class DiagnosticTools {
    private final HealthClient health;
    private final OrderJdbcRepository orders;
    private final LokiClient loki;
    private final ServiceContextRepository context;
    private final ObjectMapper json;
    private final ObservationRegistry observations;

    public DiagnosticTools(HealthClient health, OrderJdbcRepository orders, LokiClient loki,
                           ServiceContextRepository context, ObjectMapper json,
                           ObservationRegistry observations) {
        this.health = health;
        this.orders = orders;
        this.loki = loki;
        this.context = context;
        this.json = json;
        this.observations = observations;
    }

    // La descripción de @Tool orienta al modelo sobre cuándo pedir una medición nueva.
    // Los resultados se serializan como JSON para conservar estados y errores explícitos.
    @Tool("Comprueba el health actual de orders-web, orders-bff, orders-service y Grafana")
    public String checkServiceHealth() {
        return observed("checkServiceHealth", () -> asJson(health.checkAll()));
    }

    @Tool("Consulta en PostgreSQL los últimos estados de servicios, estados de órdenes y eventos recientes")
    public String readOrderDatabase() {
        return observed("readOrderDatabase", () -> asJson(orders.read()));
    }

    @Tool("Busca hasta 60 logs recientes de un servicio de órdenes en Loki, con nivel y traceId")
    public String searchServiceLogs(
            // @P describe cada argumento del esquema de herramienta enviado al modelo.
            @P("Nombre exacto: orders-bff u orders-service") String service,
            @P("Ventana de búsqueda en minutos, entre 1 y 120") int lookbackMinutes) {
        return observed("searchServiceLogs", () -> {
            // Se valida aquí aunque el modelo haya recibido la restricción en @P.
            if (lookbackMinutes < 1 || lookbackMinutes > 120) {
                return asJson(Map.of("state", "invalid_window", "error", "Usa entre 1 y 120 minutos"));
            }
            Instant now = Instant.now();
            return asJson(loki.search(service, now.minus(Duration.ofMinutes(lookbackMinutes)), now));
        });
    }

    @Tool("Lee el JSON y Markdown de contexto de microservicios, dependencias, owners y flujos")
    public String readServiceContext() {
        return observed("readServiceContext", () -> {
            try {
                return asJson(context.read());
            } catch (IOException e) {
                // La indisponibilidad queda visible para que el modelo no la interprete como ausencia de datos.
                return asJson(Map.of("state", "unavailable", "error", e.getClass().getSimpleName()));
            }
        });
    }

    private String observed(String tool, Supplier<String> action) {
        // Un span por llamada permite relacionar herramientas y petición HTTP sin
        // guardar argumentos ni resultados como atributos de observabilidad.
        return Observation.createNotStarted("diagnostics.tool", observations)
                .lowCardinalityKeyValue("tool", tool)
                .observe(action);
    }

    private String asJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            // Incluso un fallo de serialización devuelve un estado legible al modelo.
            return "{\"state\":\"serialization_failed\"}";
        }
    }
}
