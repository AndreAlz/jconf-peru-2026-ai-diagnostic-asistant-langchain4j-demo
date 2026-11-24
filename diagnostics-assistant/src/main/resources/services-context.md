# Contexto operativo de la demo

El flujo de creación comienza en `orders-web`, pasa por `orders-bff` y termina en `orders-service`, que guarda órdenes confirmadas en PostgreSQL. Ambos servicios Java envían logs y trazas a `observability` por OTLP. El asistente consulta los logs almacenados en Loki. Inventario y pago son pasos simulados dentro de `orders-service`; no existen microservicios independientes para ellos.

`MacBookM1` provoca el rechazo de pago de la demo. Esa orden y sus eventos no se guardan; los logs y trazas aportan la evidencia del fallo.

El JSON indica a Andre Alzamora como owner de orders-web y orders-bff, y a Jose Alzamora como owner de orders-service. Los demás owners siguen pendientes. Este archivo y el JSON se leen del classpath en cada diagnóstico; actualiza ambos al cambiar la arquitectura.

`diagnostics-assistant` comprueba los endpoints de orders-web, orders-bff, orders-service y Grafana. Guarda la última observación de salud de cada uno en `service_health_snapshots`, luego la consulta junto con los estados y eventos de órdenes. Esas filas son observaciones del asistente, no señales independientes de los servicios.

`diagnostics-web` es una app React separada que muestra solo un chat. Todas las preguntas se envían primero a `/api/diagnostics/ask`; si falta la clave de IA, el chat muestra el estatus obtenido desde `GET /api/diagnostics`. El agente puede solicitar un reinicio con `docker restart` solo para `orders-bff` y `orders-service`, y solo si el contenedor se encuentra detenido. Después debe volver a comprobar la salud del servicio.
