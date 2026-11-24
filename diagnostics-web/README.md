# Diagnostics Web

Interfaz React con shadcn/ui para `diagnostics-assistant`. Muestra health checks, logs de BFF y orders-service, estados de PostgreSQL y respuestas del agente.

El [diagrama de flujo PlantUML](../docs/flujo-diagnostico.puml) describe el envío de preguntas, la respuesta del backend y la consulta de evidencia local cuando falta la clave de IA.

Con Docker Compose se sirve en `http://localhost:8084`; Nginx envía `/api` a `diagnostics-assistant:8083`. Para desarrollo local ejecuta `npm ci && npm run dev` y abre `http://localhost:5174`. Vite envía `/api` a `http://localhost:8083`.

La acción **Recuperar** solo aparece para BFF y orders-service cuando se observa un fallo y el backend informa que el control Docker está habilitado. La acción envía una pregunta explícita al agente, que debe usar la herramienta de reinicio si el contenedor está detenido.
