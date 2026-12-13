---
name: quarkus-persistence
description: Implementa CDI, Jakarta REST, Hibernate ORM/Panache, Flyway y consistencia PostgreSQL.
---

# Procedimiento

Inspecciona BOM, wrapper y extensiones; agrega solo necesarias y valida compilación. Usa DTO, Bean Validation, ExceptionMapper y repositorios. Diseña migraciones con constraints, precisión decimal y semilla solo lab. Implementa bloqueos ordenados y transacción local; prueba rollback real y conflicto optimista separado. Idempotencia mediante claim SQL atómico y resultado en misma transacción. No usar persistencia reactiva ni EntityManager fuera de su contexto. Documenta equivalente Laravel DB::transaction y lockForUpdate.

Sigue AGENTS.md, docs/rules/ y los criterios del spec seleccionado. No implementes mecanismos de labs futuros. Actualiza docs/PROGRESS.md con evidencia.
