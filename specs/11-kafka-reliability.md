# LAB 11 — Consumo confiable

Estado inicial: pendiente.

## Dependencias
09, 04 (10 recomendado). Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
kafka-reliability, quarkus-persistence, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Comparar ack temprano, ack tras commit, deduplicación Inbox con UNIQUE consumidor/eventId. Fallos antes de SQL y después commit antes ack, reinicios, duplicados, deserialización inválida y versión incompatible. Retry acotado/backoff/DLQ, replay controlado. Configurar commit/failure strategies según versión. At-most/at-least/exactly-once y límites de transacciones Kafka.

## Criterios de aceptación
Evento repetido produce un efecto local; fallos transitorios recuperan, permanentes llegan DLQ; prueba reinicio y ventana commit/ack; distinguir ack de offset confirmado; SQL y CLI evidencia.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/11-kafka-reliability.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
