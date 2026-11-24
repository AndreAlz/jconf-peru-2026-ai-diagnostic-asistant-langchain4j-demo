package pe.jconf.diagnostics.infrastructure;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DockerServiceRestarterTest {
    private final DockerCommandRunner runner = mock(DockerCommandRunner.class);
    private final DockerServiceRestarter restarter =
            new DockerServiceRestarter(runner, "demo-bff", "demo-orders", true);

    @Test
    void disabledControlNeverRunsDocker() {
        var disabled = new DockerServiceRestarter(runner, "demo-bff", "demo-orders", false);
        assertEquals("disabled", disabled.restartIfStopped("orders-bff").get("state"));
        verifyNoInteractions(runner);
    }

    @Test
    void refusesServicesOutsideAllowlistWithoutExecutingCommand() {
        assertEquals("not_allowed", restarter.restartIfStopped("postgres").get("state"));
        verifyNoInteractions(runner);
    }

    @Test
    void doesNotRestartRunningContainer() {
        when(runner.run(eq(inspect("demo-bff")), any(Duration.class)))
                .thenReturn(new DockerCommandRunner.Result(0, "true", false));
        assertEquals("already_running", restarter.restartIfStopped("orders-bff").get("state"));
        verify(runner, never()).run(eq(List.of("docker", "restart", "--time", "10", "demo-bff")), any());
    }

    @Test
    void restartsOnlyStoppedAllowedContainer() {
        when(runner.run(eq(inspect("demo-orders")), any(Duration.class)))
                .thenReturn(new DockerCommandRunner.Result(0, "false", false),
                        new DockerCommandRunner.Result(0, "true", false));
        when(runner.run(eq(List.of("docker", "restart", "--time", "10", "demo-orders")), any(Duration.class)))
                .thenReturn(new DockerCommandRunner.Result(0, "demo-orders", false));
        assertEquals("restarted", restarter.restartIfStopped("orders-service").get("state"));
        verify(runner).run(eq(List.of("docker", "restart", "--time", "10", "demo-orders")), any(Duration.class));
    }

    private static List<String> inspect(String container) {
        return List.of("docker", "inspect", "--format", "{{.State.Running}}", container);
    }
}
