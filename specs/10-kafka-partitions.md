# LAB 10 — Distribución y orden de pedidos

Estado inicial: pendiente.

## Dependencias
09. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
kafka-reliability, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Topic 3 particiones, 1/3/5 consumers mismo grupo y grupos distintos; usar consumidores ligeros si RAM limitada. Claves iguales/sin clave, hot key, detener/reiniciar, rebalance, lag, reset offsets solo grupo lab detenido. Explicar assignment, committed offset, retention/compaction, ISR, replicas/acks, auto.offset.reset, max.poll.interval.ms; límites single broker.

## Criterios de aceptación
Evidencia CLI de asignación, 2 consumidores ociosos con 5, lag y recuperación, orden por partición; explicar cambio de particiones y concurrencia interna; no fingir replicación.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/10-kafka-partitions.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
