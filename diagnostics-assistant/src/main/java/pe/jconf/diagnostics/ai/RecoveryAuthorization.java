package pe.jconf.diagnostics.ai;

import java.util.Optional;
import java.util.regex.Pattern;

/** Autoriza una recuperación solo desde una petición explícita del usuario HTTP. */
public final class RecoveryAuthorization {
    private static final Pattern REQUEST = Pattern.compile(
            "^\\s*¿?\\s*(?:por favor[, ]+)?(?:(?:puedes|podrías|podrias)\\s+)?"
                    + "(?:reinicia|reiniciar|recupera|recuperar)\\s+"
                    + "(?:(?:el|al)\\s+)?(?:servicio\\s+)?"
                    + "(orders-bff|orders-service|bff)"
                    + "(?:\\s+si\\s+est[aá]\\s+(?:detenido|ca[ií]do))?\\s*[?.!]?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private RecoveryAuthorization() { }

    public static Optional<String> fromQuestion(String question) {
        if (question == null) return Optional.empty();
        // matches exige que toda la pregunta sea una orden de recuperación explícita;
        // menciones incidentales o instrucciones en la evidencia no crean permisos.
        var match = REQUEST.matcher(question);
        if (!match.matches()) return Optional.empty();
        // El alias BFF se convierte al nombre lógico que valida DockerServiceRestarter.
        return Optional.of(match.group(1).equalsIgnoreCase("bff")
                ? "orders-bff" : match.group(1).toLowerCase(java.util.Locale.ROOT));
    }
}
