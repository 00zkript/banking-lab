# ADR0004 — Calidad observable sin cambiar el contrato del dinero

Fecha:2026-12-13. Estado:aceptada para spec14.

Decisión: comisiones como cotización aislada /api/lab14/fees, con FeePolicy y estrategias
FixedFee/PercentageFee. No se cargan comisiones a las transferencias13 ni se agregan tablas.
Se reutiliza Money puro. No se introduce Factory/Decorator porque no resuelve un límite
adicional en este caso.

Refactor real: NotificationDispatcher deja de conocer FaultToleranceException. Un adaptador
ResilientProviderAdapter implementa NotificationProvider y traduce errores del interceptor
SmallRye a Unavailable del puerto. El simulador conserva Timeout/Retry/CB/Bulkhead sin ser
el puerto directamente. Los tests de infraestructura13 verifican que el comportamiento
anterior sigue vigente, y dos tests Mockito/BDD ejercitan decisiones del dispatcher.

CorrelationFilter compartido conserva/genera UUID para HTTP REST, rechaza duplicados y
valores no UUID, añade MDC y header de respuesta, y limpia contexto tras el log. Solo registra
mensaje fijo,método,status e identidad técnica: sin body,query,Authorization,owner o claves
de idempotencia. No se cambia correlationId del envelope Kafka ni se afirma tracing distribuido.
Logs JSON, Micrometer-Prometheus y health son extensiones del BOM. Body máximo64KiB.

Cobertura combinada: quarkus-jacoco instrumenta QuarkusTest y agente Maven los tests puros,
excluyendo QuarkusClassLoader para evitar doble instrumentación. JaCoCo0.8.16 alineado al
BOM; clean verify produce HTML/XML/CSV. No existe un mínimo porcentual arbitrario: invariantes,
escenarios negativos y revisión de ramas sostienen calidad. CI requiere reporte existente.

GitHub Actions suministrado conserva Java21/Compose/clean verify y cleanup always; runner
ubuntu-24.04,acciones v4 fijadas por SHA verificado,permisos contents:read,artifactos7días.
COMPOSE_PROJECT_NAME=banking-ci y eliminación de volúmenes solo en runner efímero. Localmente
no se elimina infraestructura ni datos previos. Estado remoto permanece no confirmado.

Secret scanner limitado a patrones en superficies de código/documentación; solo imprime
rutas. Fixture sintética negativa vive temporalmente en /tmp. .env.* se ignora salvo ejemplo.
No sustituye escaneo de historia, SAST/SCA ni revisión de credenciales de otros formatos.
Autorización se explica, sin simular identidad confiable con X-Client-Id. Azure queda como
ejemplo separado sin SDK/deploy ni recursos. Dockerfiles suministrados se conservan.

Hallazgo de cierre del jar: el scheduler seguía disparando tareas mientras otras extensiones
ya habían cerrado JPA. Se agrega Scheduled.ApplicationNotRunning como skipExecutionIf a los
relays12/13 y al dispatcher13. El predicado oficial evita nuevos ticks antes de startup y
después de ShutdownEvent;no oculta errores SQL ni modifica el claim. Trabajo ya iniciado
puede quedar pendiente/IN_FLIGHT y se recupera por lease;no se promete drenaje distribuido.
La comprobación del cierre del jar se añade a la evidencia operativa,además del smoke HTTP.
