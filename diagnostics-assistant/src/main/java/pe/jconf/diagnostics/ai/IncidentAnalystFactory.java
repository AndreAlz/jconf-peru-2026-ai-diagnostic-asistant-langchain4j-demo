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
        // AiServices genera el proxy de IncidentAnalyst y expone los métodos @Tool
        // de DiagnosticTools para que el modelo pueda pedir datos durante el análisis.
        var builder = AiServices.builder(IncidentAnalyst.class)
                .chatModel(model)
                .tools(tools)
                .inputGuardrails(questionGuardrail)
                // Un argumento mal formado se devuelve al modelo para que pueda corregirlo.
                .toolArgumentsErrorHandler((error, context) ->
                        ToolErrorHandlerResult.text("Argumentos de herramienta inválidos; revisa el nombre del servicio y la ventana de tiempo."))
                // Un fallo inesperado de ejecución interrumpe la invocación; no se
                // convierte en una respuesta aparentemente válida de la herramienta.
                .toolExecutionErrorHandler(ToolExecutionErrorHandler.failInvocation());
        authorizedRecoveryService.ifPresent(service ->
                builder.tools(new RecoveryTool(docker, json, observations, service)));
        return builder.build();
    }
}
