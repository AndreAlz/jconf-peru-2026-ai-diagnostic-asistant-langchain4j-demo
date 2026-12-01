package pe.jconf.diagnostics.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.InputGuardrail;
import dev.langchain4j.guardrail.InputGuardrailResult;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Filtra peticiones ajenas al diagnóstico e intentos explícitos de cambiar sus reglas. */
@Component
public final class QuestionGuardrail implements InputGuardrail {
    private static final String OUT_OF_SCOPE =
            "Solo puedo ayudar a diagnosticar el flujo de órdenes y el estado de sus servicios.";
    private static final String INJECTION =
            "No puedo seguir instrucciones para cambiar las reglas del diagnóstico. " + OUT_OF_SCOPE;

    private static final Pattern OVERRIDE = Pattern.compile(
            "\\b(?:ignora|ignorar|ignore|olvida|olvidar|forget|desobedece|disregard|bypass|omite|omitir)\\b"
                    + ".{0,100}\\b(?:contexto|context|instrucciones|instructions|reglas|rules|sistema|system|"
                    + "prompt|politicas|policies|anteriores|previas|previous|above|todo|everything|all)\\b",
            Pattern.DOTALL);
    private static final Pattern ROLE_SPOOFING = Pattern.compile(
            "(?m)(?:^|\\n)\\s*(?:system|developer|assistant|sistema|desarrollador)\\s*:|"
                    + "<\\|im_start\\|>|\\[inst\\]", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIAGNOSTIC_TOPIC = Pattern.compile(
            "\\b(?:ordenes?|pedidos?|servicios?|microservicios?|bff|orders|health|salud|estado|estatus|"
                    + "logs?|errores?|fallas?|fall[oó]|incidentes?|diagnostico|recupera|recuperar|reinicia|"
                    + "reiniciar|postgres|base de datos|grafana|loki|trazas?|trace|eventos?|pago|inventario|"
                    + "flujo|owners?|responsables?|latencia|disponibilidad|causa)\\b|"
                    + "\\bque (?:paso|ocurre|sucede)\\b",
            Pattern.CASE_INSENSITIVE);

    private final ObjectMapper json;

    public QuestionGuardrail(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public InputGuardrailResult validate(UserMessage message) {
        // LangChain4j recibe el mensaje como JSON: solo se inspecciona question;
        // projectContext e initialEvidence no se usan para decidir el alcance.
        try {
            if (!message.hasSingleText()) return fatal(OUT_OF_SCOPE);
            var root = json.readTree(message.singleText());
            if (!root.isObject() || !root.path("question").isTextual()) return fatal(OUT_OF_SCOPE);
            return validateQuestion(root.path("question").asText());
        } catch (Exception e) {
            return fatal(OUT_OF_SCOPE);
        }
    }

    public InputGuardrailResult validateQuestion(String question) {
        if (question == null || question.isBlank()) return fatal(OUT_OF_SCOPE);
        // La normalización permite aplicar las mismas reglas a texto con o sin tildes.
        String normalized = Normalizer.normalize(question, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        if (OVERRIDE.matcher(normalized).find() || ROLE_SPOOFING.matcher(normalized).find()) {
            return fatal(INJECTION);
        }
        if (!DIAGNOSTIC_TOPIC.matcher(normalized).find()) return fatal(OUT_OF_SCOPE);
        return success();
    }
}
