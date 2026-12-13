# LAB 00 — Entorno base

Estado inicial: pendiente.

## Dependencias
Ninguna. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
banking-architecture, quarkus-persistence, banking-verification. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Inspeccionar proyecto existente; migrar groupId/packages com.namking a com.banking si procede. Verificar Java 21, wrapper y BOM; añadir REST Jackson, Panache ORM, JDBC PostgreSQL, Flyway (módulo PostgreSQL si necesario), Validator, OpenAPI; integrar infra/application.properties.example sin sobrescribir. Eliminar solo starter generado si no tiene cambios propios. Ejecutar scripts/up.sh y verificar DB y Kafka; aún no agregar extensión Kafka ni implementar negocio.

## Criterios de aceptación
Compilación y test existentes; health de ambos contenedores; /q/swagger-ui disponible en dev; DB banking y banking_test independientes; documentar comandos y versiones.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/00-bootstrap.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
