# LAB 03 — Ventas transaccionales

Estado inicial: pendiente.

## Dependencias
02. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
quarkus-persistence, banking-architecture, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Venta multilínea con precio histórico y movimientos; deduplicar líneas y bloquear productos en orden estable. Variante incorrecta con commits separados, correcta @Transactional, cancelación compensatoria una sola vez. Fallos después del primer débito y antes de commit; deadlock con dos transacciones orden inverso, timeout y solución. REQUIRED/REQUIRES_NEW, checked/unchecked, aislamiento PostgreSQL, dirty checking.

## Criterios de aceptación
Rollback deja stock/venta/movimientos intactos; venta válida conserva invariantes; cancelación concurrente solo una; mostrar deadlock real controlado y recuperación, explicar anomalías reales de PostgreSQL.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/03-sales-transactions.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
