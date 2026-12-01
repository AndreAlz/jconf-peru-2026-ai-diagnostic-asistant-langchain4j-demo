package pe.jconf.diagnostics.ai;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.tool.ToolErrorHandlerResult;
import dev.langchain4j.service.tool.ToolExecutionErrorHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.observation.ObservationRegistry;
import java.util.Optional;
import org.springframework.stereotype.Component;
import pe.jconf.diagnostics.infrastructure.DockerServiceRestarter;

@Component
public class IncidentAnalystFactory {
    private final DiagnosticTools tools;
    private final DockerServiceRestarter docker;
    private final ObjectMapper json;
    private final ObservationRegistry observations;
    private final QuestionGuardrail questionGuardrail;

    public IncidentAnalystFactory(DiagnosticTools tools, DockerServiceRestarter docker,
                                  ObjectMapper json, ObservationRegistry observations,
                                  QuestionGuardrail questionGuardrail) {
        this.tools = tools;
        this.docker = docker;
        this.json = json;
        this.observations = observations;
        this.questionGuardrail = questionGuardrail;
    }

    public IncidentAnalyst create(ChatModel model, Optional<String> authorizedRecoveryService) {
        // AiServices genera el proxy de IncidentAnalyst. DiagnosticTools siempre
        // está disponible para consultar evidencia sin modificar el entorno.
        var builder = AiServices.builder(IncidentAnalyst.class)
                .chatModel(model)
                .tools(tools)
                // El guardrail vuelve a validar solo question del JSON antes de
                // enviar el mensaje al modelo; no evalúa logs ni contexto como órdenes.
                .inputGuardrails(questionGuardrail)
                // Un argumento mal formado se devuelve al modelo para que pueda corregirlo.
                .toolArgumentsErrorHandler((error, context) ->
                        ToolErrorHandlerResult.text("Argumentos de herramienta inválidos; revisa el nombre del servicio y la ventana de tiempo."))
                // Un fallo inesperado de ejecución interrumpe la invocación; no se
                // convierte en una respuesta aparentemente válida de la herramienta.
                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocation());
        // RecoveryTool no es un bean global: se crea solo si esta petición HTTP
        // autorizó explícitamente uno de los servicios recuperables.
        authorizedRecoveryService.ifPresent(service ->
                builder.tools(new RecoveryTool(docker, json, observations, service)));
        return builder.build();
    }
}
