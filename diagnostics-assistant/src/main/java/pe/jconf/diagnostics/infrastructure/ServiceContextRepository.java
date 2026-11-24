package pe.jconf.diagnostics.infrastructure;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ServiceContextRepository {
    public Map<String, String> read() throws IOException {
        // Se entregan ambos formatos al modelo: el JSON aporta datos estructurados
        // y el Markdown explica dependencias y flujo del proyecto.
        return Map.of(
                "json", readResource("services-context.json"),
                "markdown", readResource("services-context.md")
        );
    }

    private String readResource(String name) throws IOException {
        try (var in = new ClassPathResource(name).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
