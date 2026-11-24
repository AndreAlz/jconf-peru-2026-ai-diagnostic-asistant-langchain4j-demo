package pe.jconf.diagnostics.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LokiClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json;
    private final String lokiUrl;

    public LokiClient(ObjectMapper json, @Value("${diagnostics.loki-url}") String lokiUrl) {
        this.json = json;
        this.lokiUrl = lokiUrl;
    }

    public Map<String, Object> search(String service, Instant start, Instant end) {
        // Lista cerrada: el nombre que propone el modelo nunca se inserta libremente en LogQL.
        if (!"orders-bff".equals(service) && !"orders-service".equals(service)) {
            return Map.of("state", "invalid_service", "error", "Solo se permiten orders-bff y orders-service");
        }
        String query = "{service_name=\"" + service + "\"}";
        // Loki recibe tiempos Unix en nanosegundos y devuelve primero los logs recientes.
        String url = lokiUrl + "/loki/api/v1/query_range?query="
                + URLEncoder.encode(query, StandardCharsets.UTF_8)
                + "&start=" + toNanos(start) + "&end=" + toNanos(end)
                + "&limit=60&direction=backward";
        try {
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return Map.of("state", "query_failed", "httpStatus", response.statusCode(),
                        "error", shorten(response.body(), 300));
            }
            JsonNode root = json.readTree(response.body());
            if (!"success".equals(root.path("status").asText())) {
                return Map.of("state", "query_failed", "error", "Loki no devolvió status=success");
            }
            List<Map<String, Object>> entries = parseLoki(root);
            return Map.of("state", "queried", "entries", entries, "count", entries.size());
        } catch (Exception e) {
            return Map.of("state", "unreachable", "error", e.getClass().getSimpleName());
        }
    }

    public static List<Map<String, Object>> parseLoki(JsonNode root) {
        // Una respuesta puede contener varios streams; se aplanan sus entradas
        // y se preservan etiquetas útiles para correlacionar con las trazas.
        List<Map<String, Object>> entries = new ArrayList<>();
        for (JsonNode stream : root.path("data").path("result")) {
            JsonNode labels = stream.path("stream");
            for (JsonNode value : stream.path("values")) {
                if (value.size() < 2) continue;
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("timestampNs", value.get(0).asText());
                entry.put("level", labels.path("severity_text").asText("unknown"));
                entry.put("traceId", labels.path("trace_id").asText(""));
                entry.put("message", shorten(value.get(1).asText(), 1200));
                entries.add(entry);
            }
        }
        return entries.stream().limit(60).toList();
    }

    private static long toNanos(Instant instant) {
        return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
    }

    private static String shorten(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
