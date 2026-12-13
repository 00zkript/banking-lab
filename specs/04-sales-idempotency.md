# LAB 04 — Ventas y pagos idempotentes

Estado inicial: pendiente.

## Dependencias
03. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
quarkus-persistence, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
POST venta con Idempotency-Key por cliente y operación, hash canónico SHA-256, respuesta persistida. Comparar sin protección, exists antes de insert, claim atómico INSERT ON CONFLICT y transacción común. Pago simulado local, explicar API externa por separado. Respuesta perdida tras commit, retry simultáneo, TTL y conflictos.

## Criterios de aceptación
100 solicitudes misma clave/payload: una venta y un pago simulado; misma clave distinto payload 409; rollback libera claim; replay recupera respuesta; consulta SQL y pruebas concurrentes.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/04-sales-idempotency.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
