package pe.jconf.diagnostics.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class HealthClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json;
    private final String ordersUrl;
    private final String bffUrl;
    private final String webUrl;
    private final String grafanaUrl;

    public HealthClient(ObjectMapper json,
                        @Value("${diagnostics.orders-url}") String ordersUrl,
                        @Value("${diagnostics.bff-url}") String bffUrl,
                        @Value("${diagnostics.web-url}") String webUrl,
                        @Value("${diagnostics.grafana-url}") String grafanaUrl) {
        this.json = json;
        this.ordersUrl = ordersUrl;
        this.bffUrl = bffUrl;
        this.webUrl = webUrl;
        this.grafanaUrl = grafanaUrl;
    }

    public Map<String, Map<String, Object>> checkAll() {
        // Cada servicio usa su endpoint real de salud; la web solo expone /.
        return Map.of(
                "orders-bff", check(bffUrl + "/actuator/health"),
                "orders-service", check(ordersUrl + "/actuator/health"),
                "orders-web", check(webUrl + "/"),
                "observability-grafana", check(grafanaUrl + "/api/health")
        );
    }

    private Map<String, Object> check(String url) {
        try {
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            String reportedStatus = "";
            try {
                reportedStatus = json.readTree(response.body()).path("status").asText("");
            } catch (Exception ignored) {
                // Nginx y Grafana no devuelven el mismo JSON que Actuator.
            }
            // Un HTTP 200 con status=DOWN de Actuator sigue siendo no saludable.
            boolean healthy = response.statusCode() == 200 && !"DOWN".equalsIgnoreCase(reportedStatus);
            return Map.of("httpStatus", response.statusCode(),
                    "state", healthy ? "healthy" : "unhealthy",
                    "body", shorten(response.body(), 500));
        } catch (Exception e) {
            return Map.of("state", "unreachable", "error", e.getClass().getSimpleName());
        }
    }

    private static String shorten(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
