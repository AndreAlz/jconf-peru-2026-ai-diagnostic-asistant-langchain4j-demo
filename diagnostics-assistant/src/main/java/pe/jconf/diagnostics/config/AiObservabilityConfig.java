package pe.jconf.diagnostics.config;

import dev.langchain4j.observation.listener.ObservationChatModelListener;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AiObservabilityConfig {
    @Bean
    ObservationChatModelListener observationChatModelListener(ObservationRegistry observations, MeterRegistry meters) {
        // LangChain4j emite observaciones y métricas por llamada al ChatModel;
        // DiagnosisService conecta este listener al modelo que crea para cada consulta.
        return new ObservationChatModelListener(observations, meters);
    }
}
