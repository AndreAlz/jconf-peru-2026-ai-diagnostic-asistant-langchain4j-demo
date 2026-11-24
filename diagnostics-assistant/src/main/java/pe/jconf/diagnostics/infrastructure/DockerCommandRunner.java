package pe.jconf.diagnostics.infrastructure;

import java.time.Duration;
import java.util.List;

public interface DockerCommandRunner {
    Result run(List<String> command, Duration timeout);

    record Result(int exitCode, String output, boolean timedOut) { }
}
