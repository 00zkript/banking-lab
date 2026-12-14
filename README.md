# Banking Lab

Laboratorio educativo con Java 21, Quarkus, PostgreSQL y Kafka. Specs 00–14 implementados; evidencia y límites de cada verificación en [PROGRESS](docs/PROGRESS.md). Ejecución remota de GitHub Actions no confirmada.

**[Lab 0 — Pruebas técnicas y algoritmos](docs/labs/00-algorithms.md)**: seis problemas
resueltos, búsqueda lineal/binaria y cinco ordenamientos con ejemplos paso a paso.
Java puro; puede estudiarse antes del bootstrap y ejecutarse sin Docker:

```bash
./mvnw -B -Dtest=AlgorithmsTest test
java -cp target/classes com.banking.lab00.AlgorithmsDemo
```

Desde la raíz, con Java 21 y Docker Compose disponibles para los labs de infraestructura:

```bash
java -version
./mvnw -version
bash scripts/up.sh
./mvnw test
./mvnw verify
./mvnw quarkus:dev
```

**Postman:** importa la [colección](postman/Banking-Lab.postman_collection.json) y el
[entorno local](postman/Banking-Lab-Local.postman_environment.json). Incluye 86 solicitudes
con captura de IDs y tests. [Instrucciones de ejecución](postman/README.md).

Swagger UI: <http://localhost:8080/q/swagger-ui/>. OpenAPI: <http://localhost:8080/q/openapi>.
Catálogo: `/api/lab01/products`; `/hello` fue retirado.

Java se ejecuta localmente; Compose suministra un PostgreSQL y un Kafka KRaft.
Dev usa `banking`; tests usan `banking_test`. Las credenciales ficticias están en la configuración local.
Kafka está integrado para pedidos con tres grupos independientes. Catálogo persistido en `lab01_products` mediante Flyway.

Para detener infraestructura conservando datos: `docker compose stop`.
No eliminar volúmenes locales. El perfil de producción requiere configuración externa de datasource;
el bootstrap configura exclusivamente dev y test.

Consultar [guía del catálogo](docs/labs/01-catalog.md), [guía del bootstrap](docs/labs/00-bootstrap.md), [resultados](docs/PROGRESS.md)
y [especificaciones](specs/INDEX.md). Ejecutar un spec por vez.

Inventario: `POST /api/lab02/run`; [guía](docs/labs/02-inventory-concurrency.md).

Ventas: `/api/lab03`; [guía](docs/labs/03-sales-transactions.md).

Checkout idempotente: `/api/lab04/sales`; [guía](docs/labs/04-sales-idempotency.md).

Reportes: `/api/lab05/reports`; [guía](docs/labs/05-reports-streams.md).

Cotizaciones: `/api/lab06/quotes`; [guía](docs/labs/06-provider-futures.md).

Envíos dev: `/api/lab07/run`; [guía](docs/labs/07-virtual-threads.md).

Memoria aislada: `bash scripts/lab08-memory.sh`; [guía](docs/labs/08-jvm-memory.md).

Pedidos: `/api/lab09/orders`; ejecutar `bash scripts/lab09-topics.sh` antes de dev; [guía](docs/labs/09-kafka-orders.md).

Particiones CLI: `bash scripts/lab10-partitions.sh`; [guía](docs/labs/10-kafka-partitions.md).

Consumo confiable dev/test: `/api/lab11/events` y `/api/lab11/replay`; ejecutar
`bash scripts/lab11-topics.sh` antes de dev; [guía de Inbox, reintentos y DLQ](docs/labs/11-kafka-reliability.md).

Ventas con Outbox: `/api/lab12/sales`; ejecutar `bash scripts/lab12-topics.sh` antes de dev.
`BASE_URL=http://localhost:8082 bash scripts/lab12-smoke.sh --outage` comprueba la recuperación
deteniendo y arrancando temporalmente el Kafka Compose existente. Ejecutarlo fuera de las suites
de tests. [Guía del lab12](docs/labs/12-outbox.md).

Banca simulada: `/api/lab13/accounts`, depósitos/retiros, `/api/lab13/transfers` e historial/reportes.
Ejecutar `bash scripts/lab13-topics.sh` antes de dev. Smoke normal con
`BASE_URL=http://localhost:8082 bash scripts/lab13-smoke.sh`; añadir `--outage` para detener
y restaurar Kafka, fuera de las suites. [Guía de dominio, concurrencia y notificaciones](docs/labs/13-banking.md).

Calidad: `/api/lab14/fees`, `/q/health/live`, `/q/health/ready` y `/q/metrics`.
Ejecutar `bash scripts/lab14-quality.sh` y `./mvnw -B clean verify`; cobertura HTML/XML/CSV
en `target/jacoco-report/`. Smoke: `BASE_URL=http://localhost:8082 bash scripts/lab14-smoke.sh`;
añadir `--prod` al verificar el jar con experimentos bloqueados.
Smoke automatizado de jar y cierre,igual al workflow:
`LAB14_JDBC_URL=jdbc:postgresql://localhost:5432/banking_test bash scripts/lab14-runtime.sh`.
[Guía final e entrevista](docs/labs/14-quality-ci.md). Los ejemplos Azure son documentales,
sin recursos desplegados; autorización real permanece conceptual.
