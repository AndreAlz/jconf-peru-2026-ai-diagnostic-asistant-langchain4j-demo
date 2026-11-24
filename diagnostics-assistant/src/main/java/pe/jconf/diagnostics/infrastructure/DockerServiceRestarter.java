package pe.jconf.diagnostics.infrastructure;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DockerServiceRestarter {
    private final DockerCommandRunner runner;
    private final String bffContainer;
    private final String ordersContainer;
    private final boolean enabled;

    public DockerServiceRestarter(DockerCommandRunner runner,
                                  @Value("${diagnostics.docker.bff-container}") String bffContainer,
                                  @Value("${diagnostics.docker.orders-container}") String ordersContainer,
                                  @Value("${diagnostics.docker.enabled}") boolean enabled) {
        this.runner = runner;
        this.bffContainer = bffContainer;
        this.ordersContainer = ordersContainer;
        this.enabled = enabled;
    }

    public Map<String, Object> restartIfStopped(String service) {
        // El acceso a Docker es optativo y debe habilitarse en la configuración.
        if (!enabled) {
            return Map.of("service", service == null ? "" : service, "state", "disabled");
        }
        if (service == null) {
            return Map.of("service", "", "state", "not_allowed");
        }
        // Se traduce un nombre lógico permitido a un contenedor configurado;
        // ningún argumento arbitrario del modelo llega al comando Docker.
        String container = switch (service) {
            case "orders-bff" -> bffContainer;
            case "orders-service" -> ordersContainer;
            default -> null;
        };
        if (container == null) {
            return Map.of("service", service, "state", "not_allowed");
        }

        var before = running(container);
        if (before == null) {
            return Map.of("service", service, "state", "docker_unavailable_or_container_missing");
        }
        if (before) {
            return Map.of("service", service, "state", "already_running");
        }

        // Solo se reinicia un contenedor cuya inspección confirmó que está detenido.
        var restarted = runner.run(List.of("docker", "restart", "--time", "10", container), Duration.ofSeconds(20));
        if (restarted.timedOut() || restarted.exitCode() != 0) {
            return Map.of("service", service, "state", "restart_failed");
        }
        // El éxito del comando no basta: se comprueba el estado final del contenedor.
        return Map.of("service", service, "state", Boolean.TRUE.equals(running(container))
                ? "restarted" : "restart_failed");
    }

    private Boolean running(String container) {
        var result = runner.run(List.of("docker", "inspect", "--format", "{{.State.Running}}", container),
                Duration.ofSeconds(5));
        if (result.timedOut() || result.exitCode() != 0) return null;
        return switch (result.output()) {
            case "true" -> true;
            case "false" -> false;
            default -> null;
        };
    }
}
