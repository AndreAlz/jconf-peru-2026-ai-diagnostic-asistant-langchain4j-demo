package pe.jconf.diagnostics.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.Map;
import pe.jconf.diagnostics.infrastructure.DockerServiceRestarter;

/** Herramienta creada por petición, limitada al servicio autorizado por el usuario. */
public final class RecoveryTool {
    private final DockerServiceRestarter docker;
    private final ObjectMapper json;
    private final ObservationRegistry observations;
    private final String allowedService;

    public RecoveryTool(DockerServiceRestarter docker, ObjectMapper json,
                        ObservationRegistry observations, String allowedService) {
        this.docker = docker;
        this.json = json;
        this.observations = observations;
        this.allowedService = allowedService;
    }

    @Tool("Reinicia el servicio detenido que el usuario autorizó explícitamente. No acepta otro servicio")
    public String restartDownService(@P("Nombre exacto del servicio autorizado") String service) {
        // Aunque LangChain4j solo registre esta herramienta para una petición
        // autorizada, cada llamada comprueba de nuevo el servicio elegido.
        return Observation.createNotStarted("diagnostics.tool", observations)
                .lowCardinalityKeyValue("tool", "restartDownService")
                .observe(() -> {
                    // Una instrucción en logs o contexto no puede cambiar este permiso.
                    Object result = allowedService.equals(service)
                            ? docker.restartIfStopped(service)
                            : Map.of("state", "not_authorized", "service", service == null ? "" : service);
                    try {
                        return json.writeValueAsString(result);
                    } catch (JsonProcessingException e) {
                        return "{\"state\":\"serialization_failed\"}";
                    }
                });
    }
}
