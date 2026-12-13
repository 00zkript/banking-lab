# LAB 13 — Transferencias bancarias integradas

Estado inicial: pendiente.

## Dependencias
02, 03, 04, 11, 12. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
banking-architecture, quarkus-persistence, kafka-reliability, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Monolito modular hexagonal solo aquí: cuentas, depósitos/retiros simulados, transferencias, movimientos débito/crédito, historial, reportes, notificaciones. BigDecimal PEN, locks ordenados, idempotencia, Outbox/Inbox, proveedor simulado con Timeout/Retry/CircuitBreaker/Bulkhead. Explicar límites de ledger simplificado y Saga sin implementar microservicios.

## Criterios de aceptación
Conservación de dinero, saldo no negativo, 100 retiros concurrentes, transferencias inversas, rollback, duplicados, broker caído, proveedor lento; pruebas y diagramas.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/13-banking.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
