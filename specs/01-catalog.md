# LAB 01 — Catálogo empresarial

Estado inicial: pendiente.

## Dependencias
00. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
quarkus-persistence, banking-architecture, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Producto UUID, SKU único, nombre, descripción, precio PEN, stock, estado y timestamps. POST/GET/PATCH/listado paginado con filtros por nombre/estado/precio y desactivación; DTO records, mapper, repositorio Panache, CDI, validación, ExceptionMapper. Migración lab01_products. Explicar persist, find, list, count, Optional, dirty checking, flush/commit, Active Record vs Repository. Mostrar consulta SQL y breakpoint desde Resource a DB.

## Criterios de aceptación
Crear, actualizar, listar, filtrar y desactivar; 400 inválido, 404 ausente, 409 SKU repetido incluso concurrente; tests HTTP y de servicio. Sin Kafka.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/01-catalog.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
