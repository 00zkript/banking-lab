# LAB 12 — Ventas con publicación confiable

Estado inicial: pendiente.

## Dependencias
03, 09, 11. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
kafka-reliability, banking-architecture, quarkus-persistence, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Comparar publicación durante SQL y after-commit vs Outbox. Venta/stock/evento en misma transacción, relay scheduler con claim SKIP LOCKED o leases, publicación confirmada y actualización condicionada; no lock SQL durante I/O, retry/backoff/recuperación claim abandonado. Inbox consumidor. Explicar CDC/Debezium sin instalarlo y límites de orden.

## Criterios de aceptación
Kafka apagado: venta confirmada y outbox pendiente; tras recuperación publicar; rollback no genera evento; fallo tras publicar produce posible duplicado sin doble efecto; dos relays y lease expirado.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/12-outbox.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
