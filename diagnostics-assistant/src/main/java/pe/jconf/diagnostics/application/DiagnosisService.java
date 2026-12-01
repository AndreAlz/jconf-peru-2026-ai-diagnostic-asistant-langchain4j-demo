package pe.jconf.diagnostics.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.observation.listener.ObservationChatModelListener;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import pe.jconf.diagnostics.ai.IncidentAnalystFactory;
import pe.jconf.diagnostics.ai.IncidentAnalyst;
import pe.jconf.diagnostics.ai.RecoveryAuthorization;
import pe.jconf.diagnostics.infrastructure.ServiceContextRepository;

/** Prepara la consulta al modelo y coordina una ejecución del AI Service. */
@Service
public class DiagnosisService {
    private final ObjectMapper json;
    private final ServiceContextRepository context;
    private final IncidentAnalystFactory analystFactory;
    private final String apiKey;
    private final String modelName;
    private final ObservationChatModelListener modelListener;
    private final ObservationRegistry observations;

    public DiagnosisService(ObjectMapper json, ServiceContextRepository context, IncidentAnalystFactory analystFactory,
                            @Value("${diagnostics.openai-api-key}") String apiKey,
                            @Value("${diagnostics.openai-model}") String modelName,
                            ObservationChatModelListener modelListener, ObservationRegistry observations) {
        this.json = json;
        this.context = context;
        this.analystFactory = analystFactory;
        this.apiKey = apiKey;
        this.modelName = modelName;
        this.modelListener = modelListener;
        this.observations = observations;
    }

    public String answer(String question, Map<String, Object> evidence) {
        requireConfigured();
        try {
            // El listener de LangChain4j observa cada llamada al modelo, incluidas
            // las llamadas adicionales que puedan producir las herramientas.
            var model = OpenAiChatModel.builder()
                    .apiKey(apiKey)
                    .modelName(modelName)
                    .timeout(Duration.ofSeconds(30))
                    .listeners(List.of(modelListener))
                    .build();
            // El permiso de recuperación proviene únicamente de la pregunta HTTP;
            // la fábrica registra RecoveryTool solo para ese servicio y esta ejecución.
            IncidentAnalyst analyst = analystFactory.create(model, RecoveryAuthorization.fromQuestion(question));
            // Los campos JSON separan la petición del usuario de las fuentes de
            // evidencia. El modelo puede consultar datos actuales mediante @Tool.
            String request = json.writeValueAsString(Map.of(
                    "question", question,
                    "projectContext", context.read(),
                    "initialEvidence", evidence));
            // Este span abarca el análisis completo, no solo una llamada al modelo.
            return Observation.createNotStarted("diagnostics.ask", observations)
                    .lowCardinalityKeyValue("model", modelName)
                    .observe(() -> analyst.analyze(request));
        } catch (IOException e) {
            // Si falta el contexto local, el modelo no recibiría una base fiable.
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer el contexto de microservicios", e);
        } catch (RuntimeException e) {
            // Errores del proveedor o de una herramienta se presentan como fallo de la consulta.
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Falló la consulta al modelo: " + e.getClass().getSimpleName(), e);
        }
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public void requireConfigured() {
        if (!isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Falta OPENAI_API_KEY. Configura una clave nueva en .env y recrea diagnostics-assistant.");
        }
    }
}
