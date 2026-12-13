# ADR0002 — Outbox local con leases y consumidor Inbox

Fecha: 2026-12-13. Estado: aceptada para spec12.

Problema: publicar dentro de SQL permite un evento fantasma si PostgreSQL revierte después
del ack. Publicar después del commit deja una ventana sin intención durable recuperable.

Decisión: tablas lab12 independientes, importación de snapshot de catálogo solo por lectura;
reutilizar SaleRequest como DTO validado y IntegrationEvent/EventCodec/KafkaGateway como
utilidades estables. No modificar el inventario ni los contratos de lab03/04/09/11.
Venta, líneas históricas, movimientos, stock y Outbox comparten REQUIRED por CDI.

Un scheduler Quarkus local reclama hasta5 registros por invocación, uno por vez, mediante
CTE UPDATE y SELECT FOR UPDATE SKIP LOCKED en REQUIRES_NEW. Lease15s y token UUID nuevo
en cada claim; el reloj de PostgreSQL determina expiración. Publicación fuera de SQL;
SENT/retry condicionados por id/token/estado/lease aún vigente. No se mantiene un lock
mientras se espera la red. Gateway existente acota espera: max.block2s y Future.get4s.

La exclusión concurrentExecution=SKIP solo evita solapamientos del scheduler dentro de
una instancia; SQL arbitra entre instancias. Se añade únicamente quarkus-scheduler del BOM,
sin Quartz, CDC, broker adicional ni servicios cloud. Scheduler deshabilitado solo en test
para intercalar ventanas deterministas; se ejecuta realmente en el smoke dev.

Consecuencias: confirmación de publicación puede perderse y generar duplicado. Inbox y
efecto lab12 se confirman juntos; ack SmallRye posterior, commit throttled. No hay garantía
de orden global, ni por agregado cuando leases vencidos y varios relays publican; una clave
estable conserva partición, no coordina relays. No hay exactly-once entre Kafka y PostgreSQL.
Reintentos con espera1/2/4/8/16/32/60s, sin descarte automático de intención durable; requiere
observar backlog/last_error. No hay límite de retención implementado. El laboratorio no
implementa idempotencia de solicitudes HTTP ni cancelación de ventas lab12.
