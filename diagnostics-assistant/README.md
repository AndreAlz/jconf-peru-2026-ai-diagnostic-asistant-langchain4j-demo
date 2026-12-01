# Diagnostics Assistant

Servicio Java 25 para investigar el flujo de creación de órdenes. Expone la API en `http://localhost:8083`; la interfaz React se ejecuta aparte en `http://localhost:8084`.

El [diagrama de flujo PlantUML](../docs/flujo-diagnostico.puml) muestra la interacción entre el frontend, esta API, LangChain4j y las fuentes de evidencia, incluido el resumen local cuando falta la clave de IA.

## Capas

| Capa | Paquete | Responsabilidad |
| --- | --- | --- |
| Entrada HTTP | `api` | Valida la petición y expone `/api/diagnostics` y `/api/diagnostics/ask`. |
| Aplicación | `application` | Reúne la evidencia y coordina la respuesta del analista. |
| Agente | `ai` | Define el AI Service y herramientas `@Tool` de LangChain4j. |
| Infraestructura | `infrastructure` | Consulta Loki, health checks, PostgreSQL y archivos de contexto. |
| Configuración | `config` | Registra el mapper JSON y el listener de observabilidad de LangChain4j. |

`GET /api/diagnostics` reúne evidencia sin IA. Para `POST /api/diagnostics/ask`, la aplicación reúne primero esa misma evidencia y el contexto JSON/Markdown. Después crea un AI Service de LangChain4j con `DiagnosticTools`; el modelo puede volver a consultar salud, órdenes, logs de los dos servicios y contexto por medio de los métodos `@Tool`. Las consultas solo permiten nombres de servicio fijos, SQL predefinido y ventanas de logs de 1 a 120 minutos.

`POST /api/diagnostics/ask` devuelve solo `{ "answer": "..." }`. El chat envía todas las preguntas a esta ruta; si falta la clave de IA y recibe 503, obtiene el estado local desde `GET /api/diagnostics`.

`QuestionGuardrail` implementa `InputGuardrail` de LangChain4j y se registra en el AI Service. Valida solo el campo `question` del mensaje JSON; el contenido de logs y contexto no puede convertirse en la pregunta validada. El mismo guardrail se ejecuta al recibir la petición, antes de recopilar evidencia; si falla, la API responde con un mensaje de rechazo sin llamar al modelo. El mensaje de sistema también limita las respuestas al flujo de órdenes y sus servicios. Es una defensa para casos comunes, no una garantía de que toda redacción adversaria sea detectada.

`RecoveryAuthorization` reconoce una petición explícita del usuario, como `Recupera orders-bff` o `Reinicia orders-service si está detenido`. Solo entonces `IncidentAnalystFactory` registra `RecoveryTool` para esa petición y ese servicio. La herramienta rechaza cualquier otro servicio; instrucciones en logs, contexto o resultados de herramientas no pueden ampliar el permiso. `restartDownService` ejecuta `docker inspect` para comprobar que el contenedor está detenido; solo entonces ejecuta `docker restart` mediante `ProcessBuilder`, sin shell ni argumentos proporcionados directamente por el modelo. La pregunta, el contexto y la evidencia se envían como campos separados de JSON, y el mensaje de sistema marca las fuentes externas como datos no confiables. El cliente Docker está instalado en la imagen. El socket `/var/run/docker.sock` se habilita con `compose.docker-control.yaml` solamente cuando se autorice ese acceso. El socket otorga control amplio del Docker Engine, aunque la herramienta restrinja los comandos de aplicación.

La solicitud al modelo externo incluye la pregunta, el contexto y la evidencia recopilada. Las llamadas a herramientas pueden enviar evidencia adicional al modelo. Usa datos de demostración o revisa el contenido antes de configurar `OPENAI_API_KEY`.

## Observabilidad del asistente

`langchain4j-observation` conecta un `ObservationChatModelListener` al `OpenAiChatModel` que se crea para cada consulta. Registra una observación por cada llamada al modelo, su duración, errores y uso de tokens. La operación completa tiene un span `diagnostics.ask`, y cada método `@Tool` crea un span `diagnostics.tool` con el nombre de la herramienta. Estos spans cuelgan de la petición HTTP y comparten su trace ID.

Spring Boot envía trazas, métricas y logs por OTLP al servicio `observability` de Docker Compose. En Grafana (`http://localhost:3000`), busca `service.name=diagnostics-assistant` en Tempo; en Prometheus consulta métricas como `gen_ai_client_token_usage` y `diagnostics_ask_seconds_count`. La lista de métricas locales está en `http://localhost:8083/actuator/metrics`; `gen_ai.client.token.usage` aparecerá después de una respuesta del modelo que incluya conteo de tokens. No se añaden preguntas, respuestas, argumentos de herramientas ni resultados a los atributos de los spans.

Para desarrollo fuera de Compose, configura `OTLP_ENDPOINT` con la URL base del colector (por defecto `http://localhost:4318`). El muestreo está al 100 % para la demo; ajusta `management.tracing.sampling.probability` para otro entorno. El endpoint `/ask` requiere una clave válida; observar su llamada real implica enviar la pregunta y evidencia al proveedor configurado.
