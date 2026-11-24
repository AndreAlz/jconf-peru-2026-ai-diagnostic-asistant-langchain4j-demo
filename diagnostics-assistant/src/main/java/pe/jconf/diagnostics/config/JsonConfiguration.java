package pe.jconf.diagnostics.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class JsonConfiguration {
    @Bean
    ObjectMapper diagnosticsObjectMapper() {
        // Mapper compartido por la API, las herramientas y los clientes de evidencia.
        return new ObjectMapper();
    }
}
