# Progreso

## Spec 00 — 2026-12-13

Estado: PASS. Spec 00 completado; sin bloqueos pendientes.

Plan: inspeccionar proyecto y starter; integrar extensiones y perfiles; verificar infraestructura,
tests y Swagger en dev; documentar resultados. Dependencias: Java 21, Wrapper y Docker Compose;
sin dependencia de otros specs.

Contrato: sin endpoints de negocio, entidades ni transacciones de aplicación. Dev usa banking;
tests usan banking_test. Flyway administra el esquema, sin migraciones de negocio en este spec.
No agregar cliente Kafka ni duplicar infraestructura.

Inspección: com.banking ya presente; Java 21.0.13.1, Maven 3.9.16, Wrapper 3.3.4,
BOM Quarkus 4.0.2. Starter sin cambios propios respecto a HEAD; prueba original PASS (1/0/0).
Se conservaron los archivos preexistentes sin seguimiento del kit y la infraestructura suministrada.

Evidencia preliminar: bash scripts/up.sh PASS, PostgreSQL y Kafka healthy; bases con OID distintos
(banking 16384, banking_test 16385). Docker Compose 5.5.1, PostgreSQL 16.6, Kafka 4.0.2.
Primeros intentos restringidos fallaron por permisos Docker y caché Maven de solo lectura;
reintentos autorizados fuera del sandbox. Contenedor huérfano preexistente conservado.

Archivos: pom.xml, src/main/resources/application.properties, README.md,
src/test/java/com/banking/BootstrapTest.java, docs/labs/00-bootstrap.md y este progreso.
Retirados los tres archivos GreetingResource/GreetingResourceTest/GreetingResourceIT generados.
Compose, scripts, wrapper y workflow suministrados se conservaron sin modificaciones.

| Comando/verificación | Estado | Evidencia |
|---|---|---|
| java -version / ./mvnw -version | PASS | Java 21.0.13.1, Maven 3.9.16 |
| ./mvnw test (starter original) | PASS | 1 test, 0 fallos, 0 errores |
| bash scripts/up.sh / docker compose ps | PASS | PostgreSQL y Kafka healthy |
| ./mvnw -B test (primera suite nueva) | FAIL | 1/3 falla por assertion del marcador YAML; corregida solicitando JSON |
| ./mvnw -B test (final) | PASS | 3 tests, 0 fallos, 0 errores, 0 omitidos |
| ./mvnw -B clean verify | PASS | BUILD SUCCESS; 3 tests y jar generado |
| ./mvnw -B quarkus:dev -Ddebug=false | PASS | Perfil dev, puerto 8080, Flyway conecta a banking; detenido tras smoke |
| curl Swagger UI / OpenAPI / hello | PASS | HTTP 200 HTML / JSON OpenAPI 3.1.0 / HTTP 404 |
| psql en ambas bases | PASS | OIDs distintos; solo flyway_schema_history en cada esquema público |
| kafka-topics.sh --bootstrap-server localhost:9092 --list | PASS | exit 0; sin topics |
| GitHub Actions remoto / debugger | NOT RUN | Workflow revisado; pasos de debugger documentados |

Failsafe conserva skipITs=true del POM inicial; no quedan clases IT generadas.
No se afirma ejecución de tests de jar mediante Failsafe. Tests QuarkusTest reales
corrieron con PostgreSQL Compose. Kafka fue verificado mediante CLI, sin integración Java.
Avisos no bloqueantes: Flyway sin migraciones y nombre de módulo calculado por Quarkus.
La guía separa resultados esperados/observados, comandos exactos y versiones.
Logs locales: /tmp/banking-bootstrap-{test,verify,dev}.log; reportes en target/surefire-reports.

Siguiente paso: detenerse. Solo ejecutar otro spec por solicitud explícita.

## Specs 01–14

NOT RUN. Pendientes; no implementados ni ejecutados.
