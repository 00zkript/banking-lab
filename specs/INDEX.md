# Índice de especificaciones
Ejecutar una a la vez. 00 es preparación. P0: 01–05, 09–11; P1: 06–08,12; P2:13–14. Dependencias mínimas indicadas.
| Spec | Caso | Dependencias |
|---|---|---|
| [0 — Algoritmos](00-algorithms.md) | Pruebas técnicas, búsquedas y ordenamientos | Java 21 y Wrapper |
| [00](00-bootstrap.md) | Entorno base | Ninguna |
| [01](01-catalog.md) | Catálogo empresarial | 00 |
| [02](02-inventory-concurrency.md) | Inventario concurrente | 01 |
| [03](03-sales-transactions.md) | Ventas transaccionales | 02 |
| [04](04-sales-idempotency.md) | Ventas y pagos idempotentes | 03 |
| [05](05-reports-streams.md) | Reportes comerciales | 01 (03 opcional) |
| [06](06-provider-futures.md) | Cotizaciones logísticas concurrentes | 00 |
| [07](07-virtual-threads.md) | Consultas masivas de envíos | 06 |
| [08](08-jvm-memory.md) | Caché de productos y memoria | 00 |
| [09](09-kafka-orders.md) | Pedidos asíncronos con Kafka | 00 |
| [10](10-kafka-partitions.md) | Distribución y orden de pedidos | 09 |
| [11](11-kafka-reliability.md) | Consumo confiable | 09, 04 (10 recomendado) |
| [12](12-outbox.md) | Ventas con publicación confiable | 03, 09, 11 |
| [13](13-banking.md) | Transferencias bancarias integradas | 02, 03, 04, 11, 12 |
| [14](14-quality-ci.md) | Calidad, seguridad y GitHub Actions | 13 (puede adelantar CI sobre labs existentes) |
