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

## Specs siguientes

Specs00–14 completados localmente. GitHub Actions remoto no confirmado; no hay siguiente spec.

## Spec 01 — 2026-12-13

Estado: PASS; dependencia 00 PASS. Solicitud actual autoriza continuar los specs
secuencialmente y probar cada integración antes de avanzar.
Plan: DTO/entity/repository/service/resource, V1 Flyway, tests HTTP/servicio/concurrencia,
smoke dev y guía. Contrato /api/lab01/products; UUID, SKU mayúsculo único, PEN escala 2,
precio y stock no negativos, ACTIVE/INACTIVE, timestamps UTC. PATCH null omite campo.
Escrituras transaccionales en servicio CDI; flush para detectar SKU duplicado y rollback completo.
Restricción única PostgreSQL decide la carrera. Sin Kafka en este spec.

Resultados 01: ./mvnw -B clean verify PASS, 8 tests (3 bootstrap + 5 catálogo),
0 fallos/errores/omitidos; empaquetado PASS. Integraciones HTTP/JDBC reales en Surefire;
Failsafe conserva skipITs=true previo. Carrera: 201/409 y una fila; PATCH conflictivo
revierte SKU y stock. SQL test: V1 aplicada, 0 productos tras limpieza.
Smokes: bash scripts/lab01-smoke.sh PASS en 8080 y BASE_URL=http://localhost:8082
bash scripts/lab01-smoke.sh PASS en proceso propio; fixtures sintéticos inactivos conservados
en dev. Primer arranque propio en 8080 falló por puerto ocupado; no se detuvo el proceso ajeno.
Primer intento de curl en 8082 se anticipó al arranque y falló conexión; reintento PASS.
Proceso propio de verificación detenido. Infraestructura original conservada.
Fallos de desarrollo y correcciones documentados en docs/labs/01-catalog.md.
Archivos: src/main/java/com/banking/{lab01,shared}, db/migration/V1__lab01_products.sql,
ProductTest.java, scripts/lab01-smoke.sh, guía y README. Sin bloqueos.

## Spec 02 — 2026-12-13

Estado: PASS; dependencia 01 PASS.
Plan: experimento aislado lab02_inventory; variantes NAIVE/SYNCHRONIZED/LOCK/CAS/
OPTIMISTIC/PESSIMISTIC/CONDITIONAL; prueba 100 reservas, stock 10; API con límites;
verificación HTTP/SQL, guía y regresión.
Contrato: POST /api/lab02/run; attempts 1..100, initialStock 0..100, quantity 1..100,
maxRetries 1..20, una ejecución simultánea por instancia, espera global 30s.
NAIVE solo dev/test. Cada reserva SQL tiene nueva transacción; no se comparte entidad
ni EntityManager entre hilos. Filas UUID por ejecución; catálogo sin modificación.

Resultados 02: ./mvnw -B test PASS (14 tests); ./mvnw -B verify PASS (15 tests),
0 fallos/errores/omitidos. Incluye 2 JVM reales JDBC, conflicto @Version forzado y
rollback, límites HTTP y carrera ingenua determinista. Smoke siete variantes en 8082 PASS:
correctas 10/90/0/stock0; NAIVE 100 éxitos/stock9. SQL confirmó seis filas stock0 y una stock9;
version10 para SQL,1 para snapshot local. Flyway V2 en dev/test PASS.
Archivos: paquete lab02 y sus tests, V2__lab02_inventory.sql, scripts/lab02-smoke.sh,
docs/labs/02-inventory-concurrency.md. Sin cambios de comportamiento en labs previos.
Sin bloqueos. Proceso propio dev detenido; filas sintéticas dev conservadas.

## Spec 03 — 2026-12-13

Estado: PASS; dependencia 02 PASS.
Plan: importar snapshot de catálogo a lab03_products; venta/líneas/movimientos aislados,
consolidación y locks UUID ordenados; cancelación una vez; experimentos incorrectos solo test;
fallos después del primer débito/antes de commit y deadlock JDBC controlado; tests, smoke y guía.
Contrato: POST /api/lab03/products/{catalogId}/import, GET producto; POST/GET ventas,
POST /sales/{id}/cancel. Inventario, venta, líneas y movimientos en una transacción REQUIRED.
No modificar tablas lab01 ni lab02. Producto se importa una vez; SKU/precio/stock son snapshot.

Resultados 03: ./mvnw -B verify PASS, 22 tests, 0 fallos/errores/omitidos; jar generado.
Siete tests nuevos: venta/histórico/consolidación, fallos tras primer débito y antes de commit,
validación/ausencia/stock, cancelación concurrente, checked/rollbackOn/REQUIRES_NEW,
deadlock40P01 real con recuperación y Read Committed sin dirty read/con lectura no repetible.
Primera suite falló dos lecturas obsoletas JPA; se delimitaron product/get transaccionalmente.
Smoke dev en8082 PASS: venta 02795624-2da5-4a6d-bf89-50973339ccef, total31.50,
stock7->10 tras dos cancelaciones. SQL verifica una línea histórica y movimientos -3/+3.
Archivos: paquete lab03, tests SaleTest/TransactionProbe, V3__lab03_sales.sql,
scripts/lab03-smoke.sh y docs/labs/03-sales-transactions.md. Sin bloqueos. Dev propio detenido.

## Spec 04 — 2026-12-13

Estado: PASS; dependencia 03 PASS.
Plan: claim INSERT ON CONFLICT por cliente/operación/clave, SHA-256 canónico,
venta lab03 y pago simulado lab04 en transacción común; replay persistido, TTL24h sin
reutilizar claves vencidas, 100 solicitudes concurrentes, rollback y guía.
Continuidad explícita: lab04 reutiliza SaleService y tablas lab03; no cambia el contrato
HTTP normal de lab03. Nuevas tablas lab04_claims/lab04_payments. Sin API externa real.
Contrato POST /api/lab04/sales con X-Client-Id e Idempotency-Key, SaleRequest del lab03;
201 inicial y replay con mismo body persistido, Idempotency-Replayed indica replay.

Resultados04: ./mvnw -B test PASS28 tests; ./mvnw -B verify PASS29 tests, sin fallos/errores/omitidos.
100 HTTP simultáneos: una venta/un pago/un cuerpo/stock9; replay, hash canónico, TTL,
payload409, rollback libera claim y namespace por cliente PASS. Smoke dev8082 PASS:
checkout+replay mismo JSON, payload distinto409, stock8. SQL: un claim con respuesta y un pago
21.00 CAPTURED. Archivos: paquete lab04, CheckoutTest/IdempotencyComparisonTest,
V4__lab04_idempotency.sql, script/guía04 y timeout compartido en application.properties.
SaleService se une al REQUIRED exterior sin annotation de timeout incompatible con anidación;
regresión03 PASS. Sin bloqueos. Proceso dev propio detenido.

## Spec 05 — 2026-12-13

Estado: PASS; dependencia01 PASS (03 también verificado).
Plan: fixture determinista 1k/10k/100k, deduplicación por ID, agregación for/Stream/SQL
con resultados iguales, vacíos/empates, demostración de complejidad y observación HTTP.
Contrato GET /api/lab05/reports?size=1000&strategy=FOR|STREAM|SQL; size permitido0/1000/10000/100000.
Sin mutar datos previos: SQL genera el mismo fixture en CTE con generate_series.
Totales PEN escala2, promedio HALF_UP escala2, top10 por total desc y cliente asc para empates.

Resultados05: ./mvnw -B test y ./mvnw -B verify PASS35 tests,0 fallos/errores/omitidos.
FOR/STREAM/SQL equivalentes para0/1k/10k/100k, vacío/empates/parallel puro/single-use cubiertos.
495000 comparaciones vs1000 lookups hash. EXPLAIN ANALYZE real100k: external merge1768kB,
74.377ms. Smoke HTTP12 reportes PASS: total100k1681020.66 PEN,99000 únicas.
Tiempos con limitaciones en guía. Archivos: paquete/tests lab05, script/guía05. Sin DDL nuevo
ni cambios a negocio anterior. Sin bloqueos. Proceso dev propio detenido.

## Spec06 — 2026-12-13

Estado: PASS; dependencia00 PASS.
Plan:5 proveedores HTTP locales con REST Client real, secuencial/Future/CompletableFuture/
primera válida, pool compartido acotado, deadline y resultados parciales, tests de timeout/fallo.
Contrato POST /api/lab06/quotes con mode,globalTimeoutMs,providers[5: name,delayMs,fail].
GET /api/lab06/providers/{name}: simulador con latencia0..1000ms. Read timeout300ms,
connect500ms; deadline1..3000ms,2 requests simultáneos,10 workers y cola50. Sin DB/Kafka.

Resultados06: ./mvnw -B test y ./mvnw -B verify PASS41 tests,0 fallos/errores/omitidos.
REST Client real, éxito parcial/total, primera válida, timeout global/read timeout y operadores PASS.
Smoke8082 PASS: SEQUENTIAL265ms/FUTURE22ms/COMPLETABLE18ms, primera válidaBRAVO,
deadline503. Readiness inicial terminó antes del arranque; smoke posterior PASS.
Archivos: paquete/tests lab06, dependencia REST Client/Awaitility, configuración dev/test,
script/guía06. Sin DB nueva ni Kafka. Sin bloqueos; dev propio detenido.

## Spec07 — 2026-12-13

Estado: PASS; dependencia06 PASS.
Plan: hasta1000 I/O sintéticas reutilizando DelaySimulator, secuencial/pool10/pool50/
virtual/virtual+Semaphore, CPU contraste,3 mediciones, @RunOnVirtualThread y endpoint dev.
Contrato POST /api/lab07/run; tasks1..1000,delay0..5ms,limit1..100,failEvery0..1000;
una ejecución activa por instancia, timeout15s+terminación5s; sin JDBC ni HTTP masivo real.

Resultados07: ./mvnw -B test y ./mvnw -B verify PASS44 tests,0 fallos/errores/omitidos.
3 muestras de1000 IO en5 estrategias, checksum500500; CPU900/100 checksum igual PASS.
Pinning CLI Java21 con timeout10s/heap32m: reason:MONITOR, traza real guardada en
/tmp/banking-lab07-pinning.log. Smoke8082 PASS: requestVirtual=true, límites1/10/50/295/20,
1000 resultados por modo. Archivos paquete/tests lab07, script/guía07. Sin bloqueos; dev detenido.

## Spec08 — 2026-12-13

Estado: PASS; dependencia00 PASS.
Plan: programa CLI aislado con TEMPORARY/UNBOUNDED/BOUNDED/THREAD_LOCAL/THREAD_LOCAL_CLEANED,
Caffeine máximo64 entradas de64KiB; heap32..64MiB, timeout por hijo; G1/ZGC generacional,
jcmd/jstat/JFR y heap dump de fixtures sintéticas; OOM solo hijo sin límite de caché.
Sin endpoint HTTP ni datos externos. Herramientas JDK21 presentes. Archivos de diagnóstico en target/lab08.

Resultados08: script final PASS6 hijos G1/ZGC, Caffeine64, ThreadLocal retenido/limpio,
GC/jstat/JFR/thread dumps y heap dump sintético. OOM limitado al hijo: exit3 y mensaje JVM
explícito. Primer script falló por mensaje incompleto del handler OOM, corregido con flagfatal.
Perfil JFR estándar reemplazado por mínimo y entorno limpio; grabaciones finales sin eventos
SystemProcess/InitialEnvironmentVariable/InitialSystemProperty. Binarios previos propios retirados.
Artefactos finales target/lab08-G3AJj3NW; byte[]25,659,832 vs8,882,584 al limpiar ThreadLocal.
./mvnw -B verify PASS44 tests,0 fallos/errores/omitidos, jar generado. Archivos MemoryExperiment,
scripts/lab08-memory.sh, guía08 y dependencia Caffeine. Sin bloqueos. Ningún proceso hijo queda activo.

## Spec09 — 2026-12-13

Estado: PASS; dependencia00 PASS, broker Compose existente.
Plan: extensión messaging-kafka BOM, topic explícito3 particiones, pedido SQL y tres efectos
SYNC vs KAFKA,3 grupos, Emitter/Record/@Incoming/@Outgoing/@Blocking, tests y CLI.
Contrato POST /api/lab09/orders?mode=KAFKA|SYNC con customerId/amount PEN;
OrderCreated UUID/version1/correlationId/Instant y key=orderId. Publisher ack no equivale a
consumo. Dual write deliberado: pedido confirma antes de enviar; no Outbox aún.
Tests banking_test y topic/grupos UUID propios creados/eliminados con AdminClient; dev lab09.orders.

Resultados09: ./mvnw -B verify PASS47 tests,0 fallos/errores/omitidos; Emitter key/JSON,
3 grupos/efectos, SYNC y dual write PASS. Fallos previos AdminClient timeout y consulta
Awaitility sin contexto corregidos, documentados en guía. Smoke8082 PASS; SQL6 efectos
(3 por pedido), console consumer partición0/key orderId, CLI3 grupos offset1/end1/lag0 en
partición usada. Dos miembros/grupo por proceso dev8080 preexistente y propio8082; solo
se detuvo el propio. Archivos paquete/tests lab09, V5__lab09_orders.sql, scripts09,
config/POM y ADR0001. Sin bloqueos, sin nuevo broker ni DB. Topic dev conservado.

## Spec10 — 2026-12-13

Estado: PASS; dependencia09 PASS.
Plan: CLI Java con consumidores ligeros Kafka reales1/3/5, snapshots AdminClient,
tráfico particionado/key/null/hot-key, pausa/lag/recuperación, stop/restart/rebalance;
resetoffsets solo grupo propio detenido; test aislado y CLI. Sin endpoint HTTP ni tablas SQL.

Capturas finales08 archivadas antes de clean verify en /tmp/banking-lab-evidence/lab08-G3AJj3NW.

Resultados10: clean verify PASS48 tests,0 fallos/errores/omitidos; orden30/30 por key,
1/3/5 miembros e idle2, lag30->0, rebalance Stable. Import faltante corregido; predicado
restart reforzado. CLI final PASS después de corregir lectura stdin a líneas completas:
grupo lab10-demo-1797146750-13831,5 miembros(0/0/1/1/1 particiones), lagpausado30,
recuperación0 y reset a0 solo grupo3 sin miembros. Capturas target/lab10-*, logs en /tmp.
Archivos paquete/tests lab10, scripts/lab10-partitions.sh, guía10. Sin bloqueos;
consumidores del experimento cerrados. Se conserva topic/grupos demo para inspección.

## Spec11 — 2026-12-13

Estado: PASS; dependencias09/04 PASS,10 PASS.
Plan: consumidor Kafka manual acotado para observar commit/ack con precisión, Inbox+efecto
transaccionales, retry3/backoff10..20ms, DLQ y replay auditado; crash temprano y tras commit
solo hooks dev/test; reinicio real del consumidor. Topics lab11.events/lab11.dlq, grupo propio.
Contrato IntegrationEvent genérico version1/type/aggregateId/amount/currency/Instant/correlationId;
OrderRecorded es adaptación didáctica del pedido09, sin cambiar schema OrderCreated09.

Retoma: se revisaron cambios existentes, wrapper, BOM4.0.2, fuentes, configuración y reglas;
no se descartó trabajo previo. Skills kafka-reliability/quarkus-persistence/
banking-verification/learning-guide. Java21.0.13.1 y Maven3.9.16 confirmados.
Inbox y efecto comparten transacción SQL; commitSync del offset siguiente ocurre después
del retorno CDI. DLQ requiere ack del productor antes de avanzar la entrada.

| Comando/verificación final | Estado | Evidencia |
|---|---|---|
| docker compose ps | PASS | PostgreSQL16.6/Kafka4.0.2 healthy; infraestructura suministrada |
| ./mvnw -B verify | PASS | 53 tests,0 fallos/errores/omitidos; BUILD SUCCESS y jar |
| ReliabilityTest incluido en verify | PASS | 5 tests: duplicado/retry, restart commit-ack, pérdida ack temprano, DLQ/replay, rollback Inbox+efecto |
| bash scripts/lab11-topics.sh | PASS | topics dev events/dlq de1 partición |
| ./mvnw -B quarkus:dev -Ddebug=false -Dquarkus.http.port=8082 | PASS final | arranque autorizado fuera de sandbox; perfil dev,6 migraciones validadas |
| BASE_URL=http://localhost:8082 bash scripts/lab11-smoke.sh | PASS | dos publicaciones del mismo evento y una inválida aceptadas |
| SQL banking | PASS | eventId a8097e51-12a6-48f2-9778-11052697c7a8:1 Inbox,1 efecto5.00 |
| kafka-consumer-groups --describe lab11-inbox | PASS | partición0,current3/end3/lag0 |
| kafka-console-consumer lab11.dlq | PASS | INVALID_JSON e invalid-json-a8097e51-12a6-48f2-9778-11052697c7a8 |
| git diff --check | PASS | sin errores de espacios |
| Debugger, caída global del broker, GitHub Actions remoto | NOT RUN | reinicio real de cliente probado; no se detuvo el broker compartido |

Failsafe mantiene skipITs=true; integración real ejecutada mediante QuarkusTest/Surefire.
La CLI DLQ agotó timeout5s después de leer1 mensaje: imprimió TimeoutException y terminó
con exit0; no se interpreta como fallo de publicación. Intento dev restringido falló por
hostname local/permisos socket; curl inicial restringido tampoco podía abrir sockets.
Se detuvieron los intentos propios y se reintentó con autorización y TTY; readiness inicial
anticipada devolvió conexión rechazada, smoke posterior PASS. Proceso dev propio final detenido;
se conservan topics y fixtures sintéticas dev. Pruebas usan banking_test y topics/grupos UUID.

Archivos lab11, IntegrationEvent/EventCodec/KafkaGateway y mapper compartidos, V6,
KafkaTestResource extendido para aislamiento11, scripts11, guía11, README y ADR0001.
Logs /tmp/banking-lab11-verify.log, /tmp/banking-lab11-dev*.log; en TTY parte de la salida
dev quedó en la captura de sesión, no en el archivo redirigido. Reportes target/surefire-reports.
Sin bloqueos para criterios del spec11. No se implementó spec12 ni posteriores.

## Spec12 — 2026-12-13

Estado: PASS; dependencias03/09/11 PASS. Sin bloqueos.
Plan autorizado: definir contrato aislado, venta+stock+movimientos+Outbox en una transacción,
claim recuperable con token/lease, scheduler sin SQL durante I/O, Inbox; verificar rollback,
dos workers, lease expirado, duplicado tras ack y caída real Kafka; documentar y detenerse.
Skills kafka-reliability/banking-architecture/quarkus-persistence/banking-verification/
learning-guide. Inspección de status/POM/wrapper/config y fuentes previa a cambios; trabajo
del usuario conservado. Se agrega solo quarkus-scheduler del BOM4.0.2.

Contrato /api/lab12: import snapshot catálogo, GET producto/venta/Outbox y POST sales
con SaleRequest reutilizado como DTO. Tablas lab12 propias, sin modificar inventario03/04;
IntegrationEvent SaleCompleted1, key=saleId, PEN/UUID/Instant UTC. Transacción REQUIRED por
CDI para negocio e intención; append MANDATORY. Claim/sent/retry REQUIRES_NEW, relay
NOT_SUPPORTED, SKIP LOCKED y lease15s/token nuevo; transición condicionada por dueño vigente.
Backoff1..60s durable, máximo5 envíos por tick; scheduler1s real dev y off test para ventanas
deterministas. Inbox+efecto lab12 transaccionales; ack posterior y commit throttled.

Resultados finales: test focal6/0/0/0 PASS; verify59/0/0/0 y BUILD SUCCESS.
Smoke normal PASS: evento eb744ffb-d879-45e7-8a70-ed63cc08a8e4, venta
da77b6e1-b62c-41fa-9a47-4a9d1f694c75, SENT/intentos1, un efecto31.50 y stock7.
Prueba de caída real PASS: Kafka detenido, venta b917f593-2b19-4ee0-81f9-2607a7b4ffb5
confirmada y evento 237ae173-1287-469b-987f-fdc39355699f PENDING/intento1/error persistido;
tras arrancar broker, SENT/intentos4, un efecto31.50 y stock7. Kafka/PostgreSQL healthy al final.

| Comando/verificación | Estado | Evidencia |
|---|---|---|
| ./mvnw -B test -Dtest=OutboxTest | PASS | 6 tests,0 fallos/errores/omitidos;7 migraciones en banking_test |
| ./mvnw -B verify | PASS | 59 tests,0 fallos/errores/omitidos; empaquetado; Failsafe conserva skipITs=true |
| bash scripts/lab12-topics.sh | PASS | lab12.sales y lab12.dlq,1 partición, broker suministrado |
| ./mvnw -B quarkus:dev -Ddebug=false -Dquarkus.http.port=8082 | PASS | arranque dev8082, scheduler real1s |
| BASE_URL=http://localhost:8082 bash scripts/lab12-smoke.sh | PASS | venta, stock, SENT y efecto verificados |
| BASE_URL=http://localhost:8082 bash scripts/lab12-smoke.sh --outage | PASS | stop/start real del broker; venta no depende de su disponibilidad; recuperación automática |
| CLI consumer-groups lab12-inbox | PASS | partición0,current2/end2/lag0 |
| CLI console-consumer lab12.sales | PASS | 2 mensajes,key=saleId,SaleCompleted/version1/31.50/correlationId |
| SQL banking_test | PASS | sales/outbox/effects0 tras limpieza; Flyway7 success=true |
| bash -n scripts/lab12-{topics,smoke}.sh / git diff --check | PASS | sintaxis y espacios correctos |
| Debugger, CDC, CI remoto, terminación de JVM tras send | NOT RUN | CDC no instalado; ventana de caída ejercitada sin matar JVM |

Pruebas: dos workers concurrentes reclaman filas distintas, abandonado recuperable y token
obsoleto rechazado; dos sends reales del mismo eventId dejan un Inbox/efecto; rollback total
y comparación incorrecta confinada a tests. KafkaTestResource conserva aislamiento previo
y crea/elimina también topics/grupo12 UUID. Fixture de lease expira por SQL y marcador
de misma partición confirma consumo ordenado; sin sleeps de sincronización en tests.

Durante outage aparecieron errores Kafka esperados y last_error persistido, recuperados.
Una consulta de inspección SQL falló por quoting de version; corregida y reejecutada PASS.
Sin fallos en las suites nuevas. Logs /tmp/banking-lab12-{test,verify,dev,smoke,outage}.log;
consola dev TTY parcialmente en captura de sesión. Reportes target/surefire-reports.
Proceso Quarkus propio detenido; broker restaurado healthy, fixtures dev conservadas.

Archivos nuevos paquete/tests lab12, V7__lab12_outbox.sql, scripts12, guía12 y ADR0002;
modificados POM/config para scheduler/canal, KafkaTestResource para fixtures, README/progreso.
No se editaron migraciones previas ni código de negocio anterior. Specs13/14 no ejecutados.

## Spec13 — 2026-12-13

Estado: PASS; dependencias02/03/04/11/12 PASS. Sin bloqueos.
Inspección inicial: git status con trabajo previo preservado, POM/BOM4.0.2, Wrapper3.3.4,
Maven3.9.16, Java21.0.13.1, reglas/spec/índice/progreso y skills obligatorias leídos.
Skills banking-architecture/quarkus-persistence/kafka-reliability/banking-verification/
learning-guide. Solo nueva extensión smallrye-fault-tolerance del BOM.

Plan: dominio puro y puertos/adaptadores por feature ledger/events/notifications; cuentas
en cero, Money PEN escala2, depósitos/retiros simulados, transferencias y locks UUID ordenados;
claim idempotente + saldo + movimientos + operación + Outbox en REQUIRED por CDI; Inbox
y notificación durable transaccionales; proveedor simulado fuera de SQL con Timeout/Retry/
CircuitBreaker/Bulkhead; pruebas de carreras, rollback, replay, proveedor lento y broker caído;
guía, ADR y cierre. No ejecutar spec14.

Contrato: /api/lab13/accounts, cuentas/{id}/deposits|withdrawals|history, /transfers, /reports,
/events/{id} y /events/{id}/notification. Mutaciones monetarias requieren X-Client-Id e
Idempotency-Key; replay conserva Receipt original, conflicto de payload409. No TTL ni
reutilización automática de claves. Tablas lab13 propias y topics lab13.operations/lab13.dlq.
Sin saldos reales ni servicios externos. Proveedor local deduplica por eventId en su propia
transacción; no modifica dinero. Hooks limitados dev/test.

Evidencia preliminar: package -DskipTests PASS (solo compilación/paquete, no tests).
Primer test focal: 10 tests,7 fallos por assertion RESTAssured0 entero frente a0.0 JSON;
corregida comparación BigDecimal y tracking previo a assertions.7 fixtures propias de saldo0
identificadas por UUID y retiradas, sin operaciones. Segundo focal:15 tests,1 error por
Awaitility propagando CircuitBreakerOpen mientras se esperaba recuperación;8 bancarios y
3 puros PASS. Se agregó ignoreException específico, sin cambiar assertions ni protección.

Resultados finales: ProviderTest4/0/0/0 PASS; verify74/0/0/0 y BUILD SUCCESS. Se endureció
el conteo de enteros ante exponentes extremos usando long y una regresión de Money; verify
final reejecutado tras ese cambio, nuevamente74/0/0/0 PASS. Sin cambios posteriores de código.
La integración SQL/Kafka/FT corrió en Surefire/QuarkusTest; Failsafe mantiene skipITs=true.

| Comando/verificación | Estado | Evidencia |
|---|---|---|
| ./mvnw -B -DskipTests package | PASS | compilación y empaquetado inicial, no prueba funcional |
| ./mvnw -B test -Dtest=ProviderTest | PASS | 4 tests: retry, timeout, circuito y bulkhead |
| ./mvnw -B verify | PASS | 74 tests,0 fallos/errores/omitidos;15 nuevos,59 anteriores |
| ./mvnw -B verify (final tras guard de precisión) | PASS | 74/0/0/0; BUILD SUCCESS |
| bash scripts/lab13-topics.sh | PASS | lab13.operations/lab13.dlq,1 partición, broker original |
| ./mvnw -B quarkus:dev -Ddebug=false -Dquarkus.http.port=8082 | PASS | perfil dev,FlywayV8 y scheduler real |
| BASE_URL=http://localhost:8082 bash scripts/lab13-smoke.sh | PASS | depósito100,retiro10,transferencia25,replay idéntico,saldos65/25 |
| BASE_URL=http://localhost:8082 bash scripts/lab13-smoke.sh --outage | PASS | Kafka stop/start real; transferencia confirmada con evento pendiente; recuperación automática |
| POST /api/lab13/experiments/provider (delay1500ms) | PASS | HTTP503,delivered=false,attempts3; sin efectos financieros |
| Entrada inválida por console-producer y lectura DLQ | PASS | invalid-bank-spec13-fixture,dead-letter-reason=INVALID_JSON,offset original3 |
| kafka-consumer-groups --describe lab13-inbox | PASS | partición0,current7/end7/lag0 |
| SQL banking / GET reports | PASS |6 Outbox SENT,6 notificaciones DELIVERED,6 recibos;4 cuentas,total180=200 depósitos−20 retiros,2 transferencias/neto0,reconciled=true |
| SQL banking_test | PASS | cuentas/operaciones/Outbox/notificaciones/recibos0 tras limpieza;Flyway8 success=true |
| bash -n scripts13 / git diff --check | PASS | sintaxis y espacios correctos |
| Debugger, CI remoto, Saga distribuida, matar JVM tras send | NOT RUN | Saga solo explicada; duplicados ejercitados con envíos reales y omisión de confirmación local |

Smoke normal: operación61f1c41e-c47e-4e2d-b513-96d180e358e6,
evento81300c6b-01af-45f1-8ec3-a120b34f12e4,SENT1/DELIVERED1.
Outage: operación53fe16a1-f90e-4998-87e9-4b729fd1e134,
evento3ef1a245-40a4-4a2b-b62e-245b2bedaaf4,PENDING/intento1/error persistido con Kafka
apagado; al recuperar,SENT/intentos4 y DELIVERED/intento1,un recibo del proveedor y movimientos−25/+25.

Pruebas bancarias:100 retiros sobre10 soles=>10 éxitos/90 rechazos/saldo0;100 transferencias
inversas=>saldos1000/1000,total2000;100 duplicados=>un resultado original/una operación,
saldo90/10;rollback revierte ambas piernas/operación/claim/Outbox;Inbox y proveedor deduplican;
notificación lenta queda PENDING sin alterar el dinero y se recupera. Barreras/latches y
Future.get/Awaitility acotados, sin sleeps de sincronización. Dominio solo importa Java y tipos propios.

Primer probe HTTP durante live reload agotó curl6s con HTTP000; reintento con aplicación
lista y UUID distinto confirmó503/3 intentos. Durante ese reload apareció una ejecución
de scheduler tras cerrar EntityManagerFactory (Error Occurred After Shutdown); el nuevo
arranque recuperó el flujo y la inspección final confirmó todos los trabajos completados.
No se interpreta el error de ciclo de vida como éxito de una publicación.
Errores Kafka durante outage esperados y
recuperados. Kafka/PostgreSQL healthy al final; proceso Quarkus propio detenido y fixtures
dev conservadas. No se detuvo un proceso ajeno ni se duplicó infraestructura.
Logs /tmp/banking-lab13-{compile,test,test-final,provider-test,verify,verify-final,dev,smoke,
outage,provider-smoke,provider-smoke-final}.log; consola dev TTY parcialmente en captura
de sesión; reportes target/surefire-reports. Archivos nuevos paquete/tests lab13,V8,scripts13,
guía13 y ADR0003; POM/config,fixtures KafkaTestResource,README y progreso actualizados.
Sin cambios a migraciones o negocio anterior. Spec14 no ejecutado.

## Spec14 — 2026-12-13

Estado: PASS local; dependencia13 PASS. Sin bloqueos locales. GitHub Actions remoto NO CONFIRMADO.
Inspección: status/POM/wrapper/config/fuentes/workflow/Compose y reglas/spec/índice leídos;
trabajo previo preservado. Skills banking-verification/banking-architecture/learning-guide.
Plan: Strategy comisiones aislada, refactor Adapter del proveedor, pruebas JUnit/Mockito/BDD,
logs JSON con correlation ID, métricas/health, cobertura sin umbral arbitrario, revisión OWASP
y secretos, workflow reproducible con reportes/cleanup, ejemplos Azure documentales y guía final.

Contrato GET /api/lab14/fees?amount=100.50&plan=STANDARD|PREMIUM sin mutaciones ni DB nueva.
STANDARD1%,mínimo0.50/tope10.00;PREMIUM fijo0.25;PEN y HALF_UP explícito. No se cobran
comisiones sobre transferencias13. Adaptador nuevo traduce FT a Unavailable del puerto,
sin alterar transacciones ni saldo. CorrelationFilter compartido añade header UUID y MDC
validado a REST; rechaza inválidos/duplicados400, sin log de body/query/auth/key/owner.
BodyHTTP máximo64KiB; health/Prometheus operacionales sin autorización implementada.

Dependencias añadidas del BOM4.0.2: health,Micrometer-Prometheus,logging-json,Jacoco(test),
Mockito(test); pluginJaCoCo0.8.16 alineado al BOM. Agente puro excluye QuarkusClassLoader;
instrumentación QuarkusTest y JUnit comparten exec y reporte, sin gate porcentual.

Primer focal:8 tests,1 fallo porque conversión BigDecimal de query inválido devolvió404
por contrato JAX-RS. Se hizo parsing explícito acotado en el adaptador fees para dar400,
sin cambiar assertions. Se agregó prueba negativa de body413. Verificación final pendiente.
actionlint1.7.12 local PASS con shellcheck desactivado;scanner básico PASS. SHAs v4 de
checkout/setup-java/upload-artifact resueltos mediante git ls-remote. No se hizo push ni
se ejecutó workflow remoto; no se afirma CI verde en GitHub.

Resultados finales: focal9/0/0/0 PASS y clean verify83/0/0/0 PASS,170 clases analizadas por
JaCoCo. Segundo clean verify tras limitar config Jacoco a test: nuevamente83/0/0/0 y BUILD
SUCCESS. Cobertura final1390/1570 líneas88.54% y647/907 ramas71.33%; todas las31 líneas
de lab14 cubiertas,23/36 ramas. No se impuso umbral ni se afirma exhaustividad.

| Comando/verificación | Estado | Evidencia |
|---|---|---|
| ./mvnw -B test -Dtest=FeePolicyTest,NotificationBoundaryTest,QualityHttpTest (final) | PASS |9 tests,0 fallos/errores/omitidos |
| bash scripts/up.sh / scripts/lab14-quality.sh | PASS | infraestructura original healthy;scanner sin patrones soportados;fixture negativa exit1 sin revelar valor;XML bien formado |
| ./mvnw -B clean verify (final) | PASS |83 tests,0 fallos/errores/omitidos;jar y JaCoCo HTML/XML/CSV |
| test -s target/jacoco-report/jacoco.xml | PASS |reporte existente y parseado;sin jacoco:check porcentual |
| actionlint1.7.12 -shellcheck= .github/workflows/banking-ci.yml | PASS |validación local de workflow;ShellCheck no instalado |
| bash -n scripts/lab14-*.sh / git diff --check | PASS |sintaxis y espacios correctos |
| java ... -jar target/quarkus-app/quarkus-run.jar,perfil prod,127.0.0.1:8082 | PASS |config externa ficticia;DB/Kafka suministrados |
| BASE_URL=http://localhost:8082 bash scripts/lab14-smoke.sh --prod (final) | PASS |Strategy,400,413,correlation,healthUP,métrica;experimentos11/13 bloqueados404 |
| Log JSON del jar final | PASS |6 registros HTTP,MDC con correlationId/httpMethod/httpStatus;Authorization sintético ausente;sin ERROR ni claves config desconocidas |
| SQL banking antes/después del smoke | PASS |se conservan4 cuentas/6 operaciones de fixtures13;cotización y negativos sin escritura |
| Docker Compose final | PASS |PostgreSQL/Kafka healthy;sin eliminación de volúmenes locales |
| GitHub Actions remoto | NO CONFIRMADO |workflow editado/validado localmente;sin push,dispatch ni estado remoto afirmado |
| Azure Functions/APIM,imagen Docker,debugger,SAST/SCA integral | NOT RUN |ejemplos separados;Dockerfile existente revisado;no recursos reales |

Primer smoke del jar PASS,con avisos de config Jacoco(test-only) global y db-kind de runtime
contra valor fijado al compilar. Se limitó reuse-data-file a %test y se omitió db-kind del
comando de arranque (el driver PostgreSQL ya se infiere);clean verify y smoke final PASS.
Queda un aviso de Micrometer por Gauge http.server.active.requests ya registrado;contador
custom y endpoint Prometheus verificados, sin esconder el aviso ni cambiar BOM para silenciarlo.
Correlation final4731fd86-fe5c-49b0-9f0f-6e22d3aefb6f en respuesta y log. No se afirma
propagación del ID HTTP al envelope Kafka,ni autenticación/autoridad real en las rutas.

Se archivaron diagnósticos previos target/lab10-* en /tmp/banking-lab-evidence/lab14-before-clean
antes del primer clean. up.sh advirtió un contenedor huérfano preexistente;se conservó.
Proceso jar propio detenido;infraestructura/datos previos conservados. Failsafe mantiene
skipITs=true;smoke de jar es ejecución manual independiente de Surefire/Failsafe.
Logs /tmp/banking-lab14-{test,test-final,verify,verify-final,jar,jar-final,smoke,smoke-final}.log;
reportes target/surefire-reports y target/jacoco-report;exec target/jacoco-quarkus.exec.

Archivos:lab14/domain/application/adapter y tests;CorrelationFilter compartido;refactor del
adaptador de notificaciones13 y guía13;POM/config;workflow;gitignore;scripts14;ejemplos Azure;
ADR0004,guía14,README/progreso. Sin migraciones nuevas ni cambios monetarios de labs previos.
Guía final incluye SOLID,OWASP/autorización conceptual,mocks vs infraestructura,cobertura,
comparación Laravel/NestJS,10 preguntas con respuestas y ejercicio sin solución. Fin del spec14.

Hallazgo posterior al smoke: al parar el segundo jar,42 errores de scheduler (14 ticks por
cada tarea12-relay/13-relay/13-notifier) intentaron usar EntityManagerFactory ya cerrado.
La verificación anterior de ausencia de ERROR correspondía a operación/arranque, no al cierre.
Se incorporó skipExecutionIf=Scheduled.ApplicationNotRunning.class en las tres tareas,
API confirmada en quarkus-scheduler-api4.0.2 y documentación. Esto evita iniciar nuevos ticks
antes de startup y después de ShutdownEvent; no promete drenar I/O ya iniciado. Se ejecuta
otra suite completa y se repetirá arranque/smoke/apagado del jar antes de cerrar el spec.

Cierre definitivo: ./mvnw -B clean verify tras el predicado PASS83/0/0/0,BUILD SUCCESS.
bash scripts/lab14-runtime.sh PASS sobre banking:6 logs HTTP válidos,cierre12.679s,0 ERROR.
LAB14_JDBC_URL=jdbc:postgresql://localhost:5432/banking_test bash scripts/lab14-runtime.sh
PASS con la misma configuración del paso GitHub Actions:6 logs HTTP,cierre12.627s,0 ERROR,
sin Authorization sintético y gates404. Correlation finalcc9d1793-e120-4617-8867-0d2333bd8e82.
SQL banking_test cuentas/operaciones/notificaciones0 tras ejecutar el jar. Sin procesos
propios activos;PostgreSQL/Kafka healthy y datos locales conservados.

El workflow ahora ejecuta además ese smoke automatizado después de clean verify y conserva
target/lab14/runtime.jsonl como artifact. El script administra solo su PID,limita arranque/
apagado y exige mensaje de cierre completo y ningún ERROR;no declara drenaje de trabajo
en curso. actionlint/scanner/fixture negativa/XML/bash -n/git diff --check finales PASS.
Evidencia adicional:/tmp/banking-lab14-verify-lifecycle.log,
/tmp/banking-lab14-runtime-{lifecycle,ci-local}.log,/tmp/banking-lab14-runtime-dev.jsonl
y target/lab14/runtime.jsonl. Estado remoto aún NO CONFIRMADO,sin push ni recursos cloud.
Spec14 finalizado con corrección de ciclo de vida;no hay otro spec en INDEX.md.


## Lab 0 — Algoritmos y pruebas técnicas — 2026-12-13

Estado: PASS; ampliación explícita solicitada por el usuario. Se conserva el bootstrap
00 y se agrega specs/00-algorithms.md; no se ejecutan nuevos specs de infraestructura.
Git inicial limpio. Inspeccionados POM, wrapper, fuentes y configuración existentes.
Dependencias: Java 21, Wrapper y JUnit ya incluido; sin bibliotecas adicionales.
Skills aplicadas: learning-guide, java-runtime-lab y banking-verification.

Plan completado: contratos → funciones puras y demo → pruebas de invariantes y oráculos
→ guía resuelta → enlaces e informe. Package com.banking.lab00; sin REST/SQL/Kafka ni
transacciones. Null se rechaza; búsquedas retornan primer índice/-1; binaria requiere
orden ascendente. Ordenamientos retornan copia con multiplicidades preservadas.
Two Sum usa índices distintos y objetivo long; Kadane suma long y vacío OptionalLong.
Texto exacto por code points, sin normalización; delimitadores solo ()[]{}.

Implementado: Two Sum, palíndromo, anagramas, frecuencias for/Stream, delimitadores
balanceados y Kadane; búsqueda lineal/binaria; burbuja/selección/inserción/merge/quick.
Quick recurre por el lado menor para acotar pila, conservando peor tiempo cuadrático.

| Comando | Estado | Evidencia |
|---|---|---|
| java -version | PASS | OpenJDK 21.0.13.1 |
| ./mvnw -B -Dtest=AlgorithmsTest test | PASS | BUILD SUCCESS; 12 tests, 0 fallos/errores/omitidos |
| java -cp target/classes com.banking.lab00.AlgorithmsDemo | PASS | 15 líneas; suma6, índices0/1, sorts[1,2,2,4,5], original[5,1,4,2,2] |
| git diff --check | PASS | Sin errores de whitespace |
| Suite completa test/verify e integración HTTP/DB/Kafka | NOT RUN | Verificación acotada al nuevo lab puro |

Tests incluyen null, vacío, duplicados, negativos, extremos int/long y Unicode;
200 fixtures deterministas con oráculos Arrays.sort, búsqueda lineal y fuerza bruta
para Two Sum/Kadane; igualdad for/Stream; quick con 2000 ordenados y 2000 iguales.
Avisos Maven de APIs obsoletas en labs anteriores, sin fallos. No se atribuye a esta
ampliación una nueva ejecución de la suite completa ni de GitHub Actions.
Logs: /tmp/banking-lab00-algorithms-{test,demo}.log; reporte JUnit en
target/surefire-reports/TEST-com.banking.lab00.AlgorithmsTest.xml.

Archivos: src/main/java/com/banking/lab00/{InterviewProblems,SearchAlgorithms,
SortAlgorithms,AlgorithmsDemo}.java; AlgorithmsTest.java; specs/00-algorithms.md;
docs/labs/00-algorithms.md; enlaces en README, INDEX y guía bootstrap; este progreso.
Guía: ruta30/60/120min, seis problemas resueltos, trazas de búsquedas y cinco sorts,
invariantes y complejidad, Java vs framework/Laravel/NestJS, comandos, evidencia,
glosario, diez preguntas con respuesta y ejercicio sin solución. Sin bloqueos.
Fin de la ampliación solicitada; sin cambios al POM, infraestructura ni otros labs.


## Colección Postman para laboratorios — 2026-12-13

Estado: PASS. Solicitud explícita: colección importable para probar los laboratorios.
Git inicial limpio, incluido Lab0 previo ya incorporado. Revisados reglas, índice,
POM/wrapper/configuración, resources/DTO, scripts smoke y OpenAPI de la API existente.
Skill aplicada: banking-verification. Plan: inventariar contratos → generar colección
y entorno → validar esquema/scripts/rutas → ejecutar contra API → documentar.
Sin cambios a código Java, endpoints, transacciones, dependencias ni infraestructura.

Entregables: postman/Banking-Lab.postman_collection.json (v2.1, 15 carpetas,
86 solicitudes), postman/Banking-Lab-Local.postman_environment.json (solo baseUrl),
postman/README.md y enlace desde README principal. Variables de colección para IDs,
UUID únicos por carpeta, encabezados de idempotencia/correlación, asserts positivos
y negativos, seguimiento SENT/DELIVERED hasta 30 consultas separadas500ms.
Carpetas autónomas para fixtures de ventas/checkout/Outbox/banca. Labs0-algoritmos,
08 y10 son CLI; no se inventaron endpoints. No se apaga Kafka ni se borran datos.

| Validación | Estado | Evidencia |
|---|---|---|
| JSON Schema oficial Postman Collection v2.1 | PASS | jsonschema.validate; variables declaradas y headers sin duplicados |
| Rutas y métodos de negocio vs OpenAPI local | PASS | Todos coinciden con /q/openapi servido en localhost8080 |
| Sintaxis scripts Postman | PASS | 93 scripts analizados con node vm.Script |
| /q/health/ready | PASS | UP; datasource y canales Kafka disponibles |
| Newman6.2.3 colección completa | PASS | 1 iteración,91 requests,164 assertions,0 fallos,6.6s |
| git diff --check | PASS | Sin errores de whitespace |
| UI Postman / suite Maven / SQL de efectos Kafka | NOT RUN | Validación de colección vía Newman; no se afirma nueva ejecución de esos checks |

Comando final desde raíz:
npm exec --offline --cache /tmp/banking-postman-npm --package=newman -- newman run
postman/Banking-Lab.postman_collection.json -e postman/Banking-Lab-Local.postman_environment.json
--timeout-request 45000 --timeout-script 5000 --reporters cli,json
--reporter-json-export /tmp/banking-postman-run.json
Salida CLI: /tmp/banking-postman-run.log. Comando real ejecutado en una sola línea.
Instalación temporal Newman en /tmp; no cambia package.json/lockfiles del repositorio.
Red/localhost restringidos en sandbox; consultas y Newman reintentados con permisos.

Primera ejecución FAIL: SKU UUID en minúscula rechazado por contrato y Accept de métricas.
Se corrigieron SKU a mayúscula; segunda ejecución dejó2 assertions fallidas solo en métricas,
por Accept duplicado. Se consolidaron encabezados sin duplicados; tercera ejecución completa
PASS164/0. Logs previos: /tmp/banking-postman-run-{initial,second}.{log,json}.
Colección contiene86 requests distintas;91 ejecutadas por reintentos asíncronos.
Se verificó replay exacto de checkout/transferencia, saldos65/25, stock, reconciliación,
Outbox SENT y notificación DELIVERED. Ack HTTP de lab09/11 no certifica efectos locales:
la guía remite a SQL/CLI para observar Inbox/DLQ. Se conservaron fixtures sintéticos y
la aplicación/infraestructura preexistentes. Sin bloqueos; fin de esta solicitud.
