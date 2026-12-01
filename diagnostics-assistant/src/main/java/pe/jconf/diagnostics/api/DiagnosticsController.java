package pe.jconf.diagnostics.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pe.jconf.diagnostics.application.DiagnosisService;
import pe.jconf.diagnostics.application.EvidenceCollector;
import pe.jconf.diagnostics.ai.QuestionGuardrail;

@RestController
@RequestMapping("/api/diagnostics")
public class DiagnosticsController {
    private final EvidenceCollector collector;
    private final DiagnosisService diagnosisService;
    private final QuestionGuardrail questionGuardrail;

    public DiagnosticsController(EvidenceCollector collector, DiagnosisService diagnosisService,
                                 QuestionGuardrail questionGuardrail) {
        this.collector = collector;
        this.diagnosisService = diagnosisService;
        this.questionGuardrail = questionGuardrail;
    }

    @GetMapping
    public Map<String, Object> evidence(@RequestParam(defaultValue = "30") int lookbackMinutes) {
        // Esta ruta expone las fuentes directamente y funciona sin clave de IA.
        var result = collector.collect(validLookback(lookbackMinutes));
        result.put("modelConfigured", diagnosisService.isConfigured());
        return result;
    }

    @PostMapping("/ask")
    public Map<String, Object> ask(@Valid @RequestBody AskRequest request) {
        int lookback = request.lookbackMinutes() == null ? 30 : validLookback(request.lookbackMinutes());
        // Se aplica el mismo guardrail antes de consultar fuentes o crear el AI
        // Service. Una pregunta rechazada recibe un mensaje sin invocar el modelo.
        var validation = questionGuardrail.validateQuestion(request.question());
        if (!validation.isSuccess()) return Map.of("answer", validation.failures().getFirst().message());
        diagnosisService.requireConfigured();
        // Se toma una instantánea antes de llamar a LangChain4j; las herramientas
        // pueden consultar de nuevo las fuentes durante la respuesta.
        var evidence = collector.collect(lookback);
        return Map.of("answer", diagnosisService.answer(request.question(), evidence));
    }

    private int validLookback(int minutes) {
        if (minutes < 1 || minutes > 120) {
            throw new InvalidLookbackException();
        }
        return minutes;
    }

    public record AskRequest(@NotBlank @Size(max = 500) String question,
                             @Min(1) @Max(120) Integer lookbackMinutes) { }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    private static class InvalidLookbackException extends RuntimeException { }
}
