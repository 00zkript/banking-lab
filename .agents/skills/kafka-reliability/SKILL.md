---
name: kafka-reliability
description: Implementa Kafka real, producers, consumers, outbox, idempotencia de mensajes y recuperación.
---

# Procedimiento

Verifica APIs y config de versión Quarkus. Usa broker real y canales con serialización validada, claves y grupos. Relay con claim recuperable, timeout, ack real y transición condicionada; no mantener lock SQL durante I/O. Consumidor con deduplicación transaccional y ack tras commit. Prueba interrupción de broker, duplicado, DLQ y recuperación con timeout. Explica at-least-once y límites de orden/exactly-once. Proporciona comandos de inspección de topics, grupos y lag.

Sigue AGENTS.md, docs/rules/ y los criterios del spec seleccionado. No implementes mecanismos de labs futuros. Actualiza docs/PROGRESS.md con evidencia.
