# LAB 09 — Pedidos asíncronos con Kafka

Estado inicial: pendiente.

## Dependencias
00. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
kafka-reliability, quarkus-persistence, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Registrar pedido y ejecutar notificación, estadísticas, auditoría síncronas vs Kafka. Agregar extensión messaging-kafka compatible; configurar canales y serializers JSON, topics explícitos con script, grupos independientes. Evento OrderCreated con eventId/orderId/customerId/amount/occurredAt/version/correlationId; key estable. @Incoming, @Outgoing, @Channel, Emitter, CompletionStage, @Blocking. Explicar publisher ack vs consumo; aceptar dual write deliberadamente.

## Criterios de aceptación
Tres grupos reciben mismo evento; verificar efectos persistidos, latencia y fallos; CLI topic/consumer; pruebas reales y no duplicar broker Compose; documentar dual write y comparación Horizon.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/09-kafka-orders.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
