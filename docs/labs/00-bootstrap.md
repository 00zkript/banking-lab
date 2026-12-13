# LAB 00 — Entorno base

Para practicar primero Java y entrevistas, consulta el [Lab 0 de algoritmos](00-algorithms.md),
con problemas resueltos, búsquedas y ordenamientos ejecutables sin infraestructura.

## Problema, alcance y decisión

Preparar el proyecto existente para laboratorios imperativos con Java 21 y Quarkus,
sin implementar catálogo, ventas, transferencias ni consumidores Kafka.
Dependencias previas: ninguna especificación; se necesitan Java 21, Maven Wrapper,
Docker Compose y puertos locales 5432/9092/8080 disponibles.

Plan aplicado: inspeccionar Git/POM/wrapper/fuentes; definir perfiles y contratos;
integrar extensiones; ejecutar infraestructura, tests y HTTP dev; registrar evidencia.
El estado inicial tenía archivos del kit sin seguimiento; se conservaron. GroupId y
packages ya eran `com.banking`. El starter coincidía con HEAD y su test original pasó
antes de eliminar GreetingResource, GreetingResourceTest y GreetingResourceIT.

Decisión: mantener el BOM y wrapper existentes, usar únicamente la infraestructura
Compose suministrada y retirar `/hello`. No se crean capas, DTO, entidades ni repositorios
sin caso de uso. REST Jackson sustituye REST básico conservando sus capacidades.
Se agregan Panache ORM, JDBC PostgreSQL, Flyway y su módulo PostgreSQL, Validator y OpenAPI.
No se agrega extensión Kafka. No se modifica Compose ni se eliminan volúmenes.

## Contratos e invariantes

| Superficie | Contrato | Payload |
|---|---|---|
| GET `/q/openapi` | HTTP 200; documento OpenAPI, JSON si se solicita | Sin body; `Accept: application/json` |
| GET `/q/swagger-ui` | UI de documentación en dev; seguir redirección | Sin body |
| GET `/hello` | HTTP 404 tras retirar starter | Sin body |
| PostgreSQL dev | base `banking`, puerto 5432 | Credenciales ficticias locales |
| PostgreSQL test | base `banking_test`, OID distinto | Nunca usar la base dev para tests |
| Kafka | broker KRaft local saludable, puerto 9092 | Sin mensajes ni topics creados en este spec |

No hay límites transaccionales de aplicación todavía. Flyway administra su historial;
Hibernate no genera esquema. No hay migraciones de negocio. Las conexiones JDBC del test
se cierran con try-with-resources. No se hacen escrituras de negocio.
La separación es por base dentro del mismo servidor; el usuario local compartido no es
una frontera de permisos de producción. Los perfiles de datasource dev/test son explícitos
y desactivan Dev Services de DB. Kafka permanece sin cliente Java ni Dev Services Kafka.

```mermaid
flowchart LR
    HTTP[Cliente HTTP] --> Q[Quarkus local Java 21]
    Q --> DEV[(PostgreSQL banking: dev)]
    T[BootstrapTest: perfil test] --> TEST[(PostgreSQL banking_test)]
    C[Compose suministrado] --> DEV
    C --> TEST
    C --> K[Kafka KRaft: verificación CLI]
```

## Orden de lectura y recorrido real

1. `pom.xml`: `maven.compiler.release=21`; BOM Quarkus 4.0.2 administra extensiones,
   incluido `org.flywaydb:flyway-database-postgresql`. No fijar versiones individuales.
2. `.mvn/wrapper/maven-wrapper.properties`: Wrapper 3.3.4 descarga Maven 3.9.16
   y verifica el SHA-256 ya suministrado. `mvnw`/`mvnw.cmd` se conservan.
3. `compose.yaml`, `infra/init-db.sql`, `scripts/up.sh`: un PostgreSQL 16.6 y un
   Kafka 4.0.2. El script valida Compose, espera healthchecks y asegura `banking_test`
   incluso con volúmenes reutilizados. El SQL de inicialización solo corre en volumen nuevo.
4. `infra/application.properties.example` y `src/main/resources/application.properties`:
   configuración integrada desde el ejemplo, archivo destino inicialmente vacío.
   `%dev` apunta a banking; `%test` a banking_test. Flyway corre al arrancar;
   `quarkus.hibernate-orm.schema-management.strategy=none` evita DDL de Hibernate.
5. `src/test/java/com/banking/BootstrapTest.java`:
   `testProfileUsesSeparatePostgresDatabase()` obtiene conexión real, consulta
   `current_database()` y compara OIDs; `openApiDocumentIsAvailable()` valida HTTP 200
   y versión OpenAPI 3.x en JSON; `generatedGreetingWasRemoved()` valida el caso negativo 404.
6. `README.md`: comandos mínimos. `.github/workflows/banking-ci.yml`: plantilla
   suministrada, revisada sin cambios; levanta Compose, ejecuta clean verify y limpia
   infraestructura efímera en `always()`. No se ejecutó GitHub Actions remoto.

El código `try (var connection = dataSource.getConnection(); ...)` es Java: cierra
Connection, Statement y ResultSet incluso al fallar una assertion. `@Inject` y
`@QuarkusTest` son framework: CDI suministra el pool y Quarkus inicia el perfil test.
REST Assured envía la petición; OpenAPI y Swagger UI los proporciona la extensión,
sin un método resource propio. No hay métodos de producción de negocio en este corte.

## Java, Laravel y NestJS

| Concepto | Java/Quarkus | Laravel | NestJS |
|---|---|---|---|
| Dependencias compatibles | Maven Wrapper + BOM | Composer y lock | npm/pnpm y lock |
| Perfiles locales/tests | `%dev` / `%test` | `.env` / `.env.testing` | ConfigModule y entorno de test |
| Pool e inyección | Agroal y CDI | container y conexión DB | providers y driver/ORM |
| Migraciones | Flyway, SQL versionado | Artisan migrations | migraciones del ORM elegido |
| HTTP test | QuarkusTest y REST Assured | feature tests | testing module y Supertest |
| Documentación API | SmallRye OpenAPI | paquete OpenAPI elegido | SwaggerModule |

`DB::transaction` y una transacción del ORM en NestJS equivalen conceptualmente al
límite de servicio `@Transactional` en Quarkus. No se necesita ninguno en bootstrap.
`lockForUpdate` corresponde a un bloqueo SQL de fila; tampoco se implementa aquí.

## Comandos reproducibles

Desde la raíz:

```bash
java -version
./mvnw -version
docker compose version
bash scripts/up.sh
./mvnw -B test
./mvnw -B clean verify
./mvnw -B quarkus:dev -Ddebug=false
```

En otra terminal, con dev iniciado:

```bash
curl --fail --silent --show-error --max-time 10 -L -o /tmp/banking-swagger.html -w 'Swagger HTTP %{http_code}\n' http://localhost:8080/q/swagger-ui
curl --fail --silent --show-error --max-time 10 -H 'Accept: application/json' http://localhost:8080/q/openapi
curl --silent --show-error --max-time 10 -o /tmp/banking-hello.txt -w 'Hello HTTP %{http_code}\n' http://localhost:8080/hello
```

Inspección SQL y broker (todos ejecutados):

```bash
docker compose ps
docker compose exec -T postgres postgres --version
docker compose exec -T postgres psql -U banking -d postgres -c "SELECT datname, oid FROM pg_database WHERE datname IN ('banking','banking_test') ORDER BY datname"
docker compose exec -T postgres psql -U banking -d banking -c "SELECT current_database(); SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename"
docker compose exec -T postgres psql -U banking -d banking_test -c "SELECT current_database(); SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename"
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --version
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

Para depurar: iniciar `./mvnw quarkus:dev` (sin `-Ddebug=false`), adjuntar debugger
remoto al puerto 5005. Como no hay resource propio, un breakpoint en
`BootstrapTest.testProfileUsesSeparatePostgresDatabase()` requiere ejecutar/debuggear
ese test desde el IDE; inspeccionar `connection.getCatalog()` y el resultado SQL.
Estos pasos de debugger son propuestos, no ejecutados en esta sesión.
Detener dev con Ctrl+C; `docker compose stop` conserva datos (opcional, no ejecutado).
Para ejecutar el jar en perfil prod se debe suministrar configuración externa de datasource;
el bootstrap solo configura dev/test. No se ha certificado un despliegue productivo.

## Resultados esperados y observados

Fecha de ejecución: 2026-12-13, America/Lima.
Java observado: OpenJDK Ubuntu 21.0.13.1; Maven 3.9.16; Wrapper 3.3.4;
Quarkus/BOM 4.0.2; Compose 5.5.1; PostgreSQL 16.6; Kafka CLI 4.0.2.

| Comprobación | Esperado | Observado |
|---|---|---|
| Test original antes de retirar starter | Pasa | PASS: 1 test, 0 fallos, 0 errores |
| `bash scripts/up.sh` | Ambos healthy | PASS: postgres y kafka healthy |
| Identidad de DBs | Bases diferentes | PASS: banking OID 16384; banking_test OID 16385 |
| `./mvnw -B test` final | 3 tests pasan | PASS: 3 tests, 0 fallos, 0 errores, 0 omitidos |
| `./mvnw -B clean verify` | Compila, prueba y empaqueta | PASS: BUILD SUCCESS, 3 tests; jar generado |
| Esquemas públicos dev/test | Sin tablas de negocio | PASS: solo flyway_schema_history en cada base |
| Kafka `--list` | CLI exit 0 | PASS: exit 0, sin topics |
| Swagger UI dev | HTML HTTP 200 | PASS: HTTP 200; HTML con swagger-ui-bundle.js |
| OpenAPI dev | HTTP 200, spec válido | PASS: JSON 3.1.0, paths vacío |
| Starter retirado | HTTP 404 | PASS: HTTP 404 |

La primera ejecución sin permisos ampliados falló por acceso al socket Docker y por caché
`~/.m2` de solo lectura. Se reintentó con autorización. La primera suite nueva tuvo
1 fallo: una assertion suponía que el YAML empezaba por `openapi:` y recibió `---`.
Se corrigió solicitando JSON y validando el campo `openapi`; no se desactivaron pruebas.
Flyway avisa que no hay migraciones; es esperado al no haber esquema de negocio.
Quarkus calcula el nombre de módulo al no haber uno explícito: advertencia no bloqueante.
Compose informó un contenedor huérfano preexistente `banking-lab-kafka-volume-init-1`;
se conservó. No se crearon brokers ni bases adicionales.
`clean verify` ejecutó Surefire y generó `target/quarkus-app/quarkus-run.jar`;
Failsafe informa tests omitidos por el `skipITs=true` preexistente y no hay clases IT.
No se modificó ese ajuste ni se atribuyen verificaciones de jar ejecutado a Failsafe.
Logs de esta sesión: `/tmp/banking-bootstrap-test.log`, `/tmp/banking-bootstrap-verify.log`
y `/tmp/banking-bootstrap-dev.log`; reportes regenerables en `target/surefire-reports/`.

## Alternativas y límites

Dev Services serviría para infraestructura efímera, pero este entorno usa Compose compartido.
H2 simplificaría tests, pero no verificaría PostgreSQL real. Crear un endpoint de estado propio
no aporta al bootstrap: se usan OpenAPI, HTTP y healthchecks Compose.
No se crea una migración vacía para ocultar el aviso de Flyway. Los tests futuros deben
seguir usando banking_test; el bootstrap no prueba invariantes de negocio posteriores.

## Preguntas con respuestas

1. ¿Por qué no migramos packages? Ya estaban en com.banking; no había com.namking.
2. ¿Qué asegura el BOM? Versiones compatibles para las dependencias administradas.
3. ¿Panache crea tablas aquí? No: no hay entidades y se desactiva generación de esquema.
4. ¿Qué protege banking de los tests? La URL explícita del perfil test y la assertion JDBC.
5. ¿Por qué Flyway avisa? No hay migraciones todavía; no implica fallo de conexión.
6. ¿Kafka healthy prueba consumidores Java? No; prueba disponibilidad del broker con CLI.
7. ¿Por qué `/hello` da 404? Se retiró el starter generado sin cambios propios.
8. ¿Verify implica ejecutar IT? Solo si están configurados y existen; aquí hay tres tests
   QuarkusTest en Surefire, sin clases IT tras retirar el starter.
9. ¿Qué falta para prod? Configuración externa, requisitos y verificaciones fuera del spec 00.
10. ¿Por qué no limpiar volúmenes? Contienen datos persistentes del usuario y no es necesario.

## Ejercicio de réplica (sin solución)

En una copia aislada, cambia solo el datasource del perfil test para que apunte por error
a banking. Predice qué assertion fallará, ejecuta BootstrapTest y explica la evidencia.
Restaura la URL antes de continuar. No ejecutes este ejercicio contra datos propios.
