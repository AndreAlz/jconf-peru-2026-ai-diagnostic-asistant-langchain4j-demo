package pe.jconf.diagnostics.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LokiClientTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void parsesLokiStreamsAndKeepsTraceContext() throws Exception {
        var payload = json.readTree("""
                {"status":"success","data":{"result":[{"stream":{
                  "service_name":"orders-service","severity_text":"ERROR","trace_id":"abc123"
                },"values":[["1795000000000000000","Pago rechazado para el pedido 42"]]}]}}
                """);
        var entries = LokiClient.parseLoki(payload);
        assertEquals(1, entries.size());
        assertEquals("ERROR", entries.getFirst().get("level"));
        assertEquals("abc123", entries.getFirst().get("traceId"));
        assertEquals("Pago rechazado para el pedido 42", entries.getFirst().get("message"));
    }
}
