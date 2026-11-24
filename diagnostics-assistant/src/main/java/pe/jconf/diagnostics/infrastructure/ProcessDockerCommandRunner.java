package pe.jconf.diagnostics.infrastructure;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class ProcessDockerCommandRunner implements DockerCommandRunner {
    @Override
    public Result run(List<String> command, Duration timeout) {
        try {
            // ProcessBuilder recibe argumentos separados y no interpreta una shell.
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                // El tiempo límite evita dejar una petición bloqueada por Docker.
                process.destroyForcibly();
                return new Result(-1, "", true);
            }
            // Inspect y restart devuelven respuestas breves; se limita la salida del proceso.
            String output = new String(process.getInputStream().readNBytes(500), StandardCharsets.UTF_8).trim();
            return new Result(process.exitValue(), output, false);
        } catch (Exception e) {
            return new Result(-1, e.getClass().getSimpleName(), false);
        }
    }
}
