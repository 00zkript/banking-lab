# LAB12 — Ventas con publicación confiable

## Problema, dependencias y recorrido de lectura

Dependencias03/09/11 verificadas PASS en PROGRESS. Este lab implementa únicamente el spec12.
Skills: kafka-reliability, banking-architecture, quarkus-persistence, banking-verification,
learning-guide. Java21 imperativo, Quarkus4.0.2 del BOM y PostgreSQL/Kafka Compose existentes.

- 30 minutos: contrato HTTP, OutboxSales.create, migraciónV7 y smoke.
- 60 minutos: OutboxStore.claim/sent/retry, OutboxRelay y OutboxConsumer/OutboxInbox.
- 120 minutos: OutboxTest, comparación incorrecta, caída Kafka y recuperación, ADR0002.

Confirmar una venta exige conservar su intención de publicación aunque Kafka esté apagado.
Un callback en memoria después del commit no sobrevive a la muerte del proceso. Una llamada
a Kafka dentro de la transacción SQL tampoco incorpora Kafka a esa transacción.

```mermaid
flowchart TD
    HTTP[POST sales] --> TX[SQL: stock + venta + líneas + movimientos + Outbox]
    TX --> COMMIT[Commit PostgreSQL y respuesta 201]
    COMMIT --> CLAIM[Scheduler: claim SQL corto con token y lease]
    CLAIM --> SEND[Sin transacción SQL: publicar y esperar ack Kafka]
    SEND -->|Ack| SENT[SQL: SENT si token y lease siguen vigentes]
    SEND -->|Fallo o incertidumbre| RETRY[SQL: PENDING con backoff]
    RETRY --> CLAIM
    CLAIM -->|Caída del relay| EXPIRE[Lease expira: otro relay recupera]
    EXPIRE --> CLAIM
    SEND --> K[lab12.sales]
    K --> INBOX[SQL: Inbox + efecto local]
    INBOX --> ACK[Ack SmallRye tras commit SQL; offset throttled]
```

## Contratos e invariantes

Rutas `/api/lab12`, tablas `lab12_*`, topic `lab12.sales` y DLQ `lab12.dlq`, una partición
en la demo. Grupo `lab12-inbox`, identidad `lab12-effects`; pruebas usan nombres UUID y
banking_test. No se comparten tablas mutables con otros labs: se importa un snapshot del
catálogo lab01. Se reutiliza su servicio de lectura y SaleRequest del lab03, sin invocar
su caso de uso ni modificar sus tablas. Una importación repetida devuelve409.

| Método y ruta | Entrada | Resultado |
|---|---|---|
| POST /products/{catalogId}/import | UUID de catálogo existente | 201 snapshot,409 si ya existe |
| GET /products/{id} | UUID | 200 stock local,404 ausente |
| POST /sales | JSON con lines[{productId,quantity}] | 201 {sale,eventId}, Location a GET venta |
| GET /sales/{id} | UUID | 200 venta con precio histórico,404 ausente |
| GET /outbox/{eventId} | UUID | estado,intentos,próxima fecha,lease,sentAt,lastError;404 ausente |

Cantidades1..10000 por línea, hasta100 líneas no nulas; se consolidan por UUID antes de
bloquear productos en orden estable. Stock nunca negativo; precio histórico PEN escala2;
total suma precios por cantidades. Invariantes SQL: FK, CHECK y unicidad por venta/producto.
Error de validación400, ausencia404, stock insuficiente409. El precio del snapshot no se
sincroniza con catálogo. No hay endpoint de cancelación ni idempotencia HTTP en este spec.

El evento IntegrationEvent tiene eventId UUID estable, type=SaleCompleted, version1,
aggregateId=saleId, amount=total, currency=PEN, occurredAt UTC y correlationId UUID.
La key Kafka es saleId; reintentos preservan payload, key y eventId.

## Archivos y métodos explicados

`src/main/java/com/banking/lab12/OutboxResource.java` adapta HTTP a `OutboxSales` y
`OutboxStore.get`. No confirma Kafka antes de devolver201: confirma negocio e intención.

`OutboxSales.create` se invoca por CDI, con REQUIRED. Consolidación y locks ocurren antes
de los débitos. Persiste OutboxSale y SalesProduct con JPA, y líneas/movimientos con SQL
nativo mediante el EntityManager del repositorio Panache OutboxStore. `store.append` exige
MANDATORY: no puede insertar una intención aislada del caso de uso. El flush valida FK y
restricciones, pero no sustituye al commit del interceptor CDI. La prueba de rollback exterior
revierte incluso después de todos los INSERT/flush. `get` construye records separados de JPA.

`V7__lab12_outbox.sql` agrega las tablas sin editar migraciones anteriores. OutboxEntry
modela estados PENDING, IN_FLIGHT y SENT. Índices parciales sirven para pendientes y leases.

`OutboxStore.claim` selecciona un registro elegible por created_at/id, omite locks ajenos
con SKIP LOCKED y actualiza estado/token/lease/intentos en una transacción nueva. También
puede elegir IN_FLIGHT vencido. Devuelve un record separado, nunca una entidad gestionada
para compartir entre hilos. PostgreSQL clock_timestamp fija elegibilidad y vencimiento.

```sql
WHERE id=:id AND state='IN_FLIGHT'
  AND lease_token=:token AND lease_until>clock_timestamp()
```

Ese predicado en `sent` y `retry` evita que un relay antiguo confirme el trabajo de un
nuevo dueño. Un token vencido falla incluso antes de ser reemplazado. No impide físicamente
que el relay antiguo publique: por eso la deduplicación del consumidor sigue siendo necesaria.

`OutboxRelay.tick` es NOT_SUPPORTED, máximo5 claims por llamada, uno por vez. `deliver`
espera el ack real de KafkaGateway antes de intentar SENT. Un fallo acotado deja PENDING
y last_error genérico, sin filtrar datos internos. Backoff1/2/4/8/16/32/60s, guardado en SQL,
con intentos posteriores hasta recuperación; no descarta una intención por agotar un contador.
Cada envío espera como máximo max.block2s más Future.get4s; lease15s permite margen sin
garantizar que una pausa arbitraria de JVM no lo exceda. Una caída antes de actualizar el
estado conserva IN_FLIGHT hasta expiración. No hace falta una tarea que borre claims.

El scheduler usa quarkus-scheduler del BOM, cada1s y concurrentExecution=SKIP local.
La coordinación entre instancias se hace en SQL, no por esa anotación. En tests
`%test.lab12.relay.every=off` permite intercalar operaciones sin carrera con el scheduler;
el smoke ejecuta el scheduler real. API comprobada con la
[referencia oficial de Quarkus](https://quarkus.io/guides/scheduler-reference/), además de
compilación y ejecución con4.0.2. No se añadió Quartz.

`OutboxConsumer.consume`: @Incoming outbox-effects, @Blocking y POST_PROCESSING explícito.
Valida JSON/schema/type y llama al servicio CDI `OutboxInbox.apply`. Este inserta Inbox
UNIQUE(consumer_id,event_id) con ON CONFLICT y efecto local en la misma transacción.
El retorno CDI ocurre tras commit; recién después SmallRye recibe ack lógico. Offset
persistido por commit-strategy=throttled puede demorarse: la deduplicación cubre redelivery.
failure-strategy=dead-letter-queue dirige fallos al topic configurado; su corrección/replay
requiere diagnóstico. No se añade un segundo sistema de reintentos de consumo en este lab.

## Comparación y límites

| Variante | Ventana de fallo | Resultado demostrado |
|---|---|---|
| Publicar durante SQL | Kafka ack, después rollback SQL | efecto consumidor para venta inexistente |
| Publicar tras commit sin registro durable | commit SQL, caída antes del callback/send | venta sin evento recuperable |
| Outbox | ack Kafka, caída antes de SENT | posible duplicado; Inbox conserva un efecto |

Las primeras dos variantes viven solo en OutboxTest; no hay endpoint inseguro. La ventana
de caída después de publicar se construye con ack real, omisión de SENT y expiración de lease
por SQL de fixture. No se afirma que se mate la JVM en esa prueba.

At-least-once necesita que los procesos vuelvan a ejecutarse y las dependencias se recuperen.
Idempotencia del productor no une dos envíos lógicos ni PostgreSQL con Kafka. Outbox+Inbox
protegen publicación eventual y efecto local por identidad; no prometen exactly-once global,
ni efectos externos únicos. Las filas SENT no se purgan automáticamente.

Ordenar claims y usar key estable no asegura orden por agregado entre dos relays: uno puede
demorarse, vencer su lease o reintentar mientras otro publica. Esta demo publica un evento
por venta. Para varios eventos por agregado se necesitaría secuencia y coordinación explícita,
o rechazo de secuencias antiguas en consumidor. No se implementa esa ampliación.

CDC/Debezium puede leer cambios confirmados desde WAL y convertir la Outbox a Kafka,
evitando polling de aplicación; requiere connector, offsets y operación de replication slots.
También puede redeliverar y necesita evolución de schema/deduplicación. Se explica como
alternativa; no se instala. Transacciones Kafka solo resuelven atomicidad dentro de Kafka.

Java aporta records, UUID, bucles y estructuras ordenadas. Quarkus/CDI/JTA delimita SQL,
Panache/JPA administra entidades, PostgreSQL arbitra locks/claims y Kafka administra el log.
Laravel DB::transaction con lockForUpdate tiene el mismo límite local; afterCommit evita
enviar antes del commit, pero un callback sin persistencia no elimina la ventana de caída.
NestJS con transacción de TypeORM/Prisma necesita propagar el mismo contexto transaccional
a venta y Outbox; un cron o provider singleton tampoco coordina varias instancias por sí solo.

## Comandos reproducibles y observación

```bash
bash scripts/up.sh
bash scripts/lab09-topics.sh
bash scripts/lab11-topics.sh
bash scripts/lab12-topics.sh
./mvnw -B test -Dtest=OutboxTest
./mvnw -B verify
./mvnw -B quarkus:dev -Ddebug=false -Dquarkus.http.port=8082
# En otra terminal:
BASE_URL=http://localhost:8082 bash scripts/lab12-smoke.sh
BASE_URL=http://localhost:8082 bash scripts/lab12-smoke.sh --outage
```

`--outage` detiene realmente solo el Kafka Compose suministrado; confirma una venta con el
broker apagado, espera un fallo de envío persistido, arranca Kafka y comprueba SENT y un
efecto SQL. Un trap restaura el broker si el script falla durante la interrupción. Evitar
ejecutar esa observación simultáneamente con suites que necesitan Kafka. Conserva fixtures.

Payload completo, usando un UUID de producto importado mediante el script:

```bash
curl --fail-with-body --max-time 10 -H 'Content-Type: application/json' \
  -d '{"lines":[{"productId":"22222222-2222-4222-8222-222222222222","quantity":3}]}' \
  http://localhost:8082/api/lab12/sales
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT id,state,attempts,available_at,lease_until,last_error FROM lab12_outbox ORDER BY created_at; SELECT consumer_id,event_id,sale_id,amount FROM lab12_effects; SELECT sale_id,product_id,delta FROM lab12_movements'
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group lab12-inbox
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic lab12.sales --from-beginning --max-messages 1 --timeout-ms 10000 --property print.key=true --property print.partition=true
```

Debugger propuesto: breakpoint en append, salir de create y observar commit; detenerse
después de claim y verificar que otra conexión puede consultar/actualizar la fila sin lock
del relay; paso sobre publish y detener antes de sent. Pausar más de15s puede expirar lease:
no interpretar la pausa como prueba de exclusión de publicación.

## Resultados esperados y observados

Esperados: rollback sin stock debitado ni Outbox; dos relays con claims distintos; dueño
vencido no actualiza; caída tras ack causa dos copias y un efecto; Kafka apagado permite201
y PENDING, recuperación permite SENT y un efecto. Pruebas sin sleeps de sincronización:
barrier, Future.get acotado, Awaitility y expiración SQL explícita de fixtures.

Observado el2026-12-13: `./mvnw -B test -Dtest=OutboxTest` PASS,6 tests,0 fallos/errores/omitidos,
migraciónV7 aplicada en banking_test. `./mvnw -B verify` PASS,59 tests/0 fallos/0 errores/
0 omitidos y BUILD SUCCESS; integración real en Surefire, Failsafe conserva skipITs=true.

Smoke normal PASS: venta `da77b6e1-b62c-41fa-9a47-4a9d1f694c75`, evento
`eb744ffb-d879-45e7-8a70-ed63cc08a8e4`, stock7, SENT/intentos1 y un efecto31.50.
Smoke `--outage` PASS: con Kafka detenido, venta `b917f593-2b19-4ee0-81f9-2607a7b4ffb5`
confirmada, evento `237ae173-1287-469b-987f-fdc39355699f` PENDING/intentos1 y
last_error=KAFKA_SEND_FAILED_OR_UNCERTAIN. Tras arrancar Kafka, SENT/intentos4,
stock7 y un efecto31.50. No se perdieron intención ni venta durante la indisponibilidad.

CLI mostró partición0,current-offset2/log-end-offset2/lag0 para lab12-inbox y dos eventos
con key=saleId en console-consumer. SQL banking_test: cero sales/Outbox/efectos tras limpieza;
Flyway7 success=true. PostgreSQL y Kafka healthy al finalizar; proceso Quarkus propio detenido.
Se conservaron fixtures dev. Sintaxis de scripts y git diff --check PASS.

Sin fallos de las suites nuevas. La primera consulta manual de inspección de versión Flyway
falló por quoting SQL; se corrigió y reejecutó. Los errores de red Kafka durante outage fueron
esperados y se recuperaron. Debugger/CDC/CI remoto y muerte de JVM: NOT RUN. La prueba de
ventana tras send usa omisión del update y lease expirado con dos envíos Kafka reales.
Dos relays se ejercitan como workers concurrentes en una JVM, no como dos procesos desplegados.

Logs `/tmp/banking-lab12-{test,verify,dev,smoke,outage}.log`, reportes en
`target/surefire-reports`. Parte de la consola dev TTY permanece en captura de sesión.

## Preguntas con respuestas

1. ¿Por qué publicar en SQL es insuficiente? Kafka no revierte cuando PostgreSQL revierte.
2. ¿After-commit basta? Un callback solo en memoria puede perderse después del commit.
3. ¿Qué confirma201? Venta, stock, movimientos y la intención durable; no consumo remoto.
4. ¿SKIP LOCKED evita duplicados para siempre? Solo evita reclamar simultáneamente una fila bloqueada; el lease puede vencer.
5. ¿Para qué sirve el token? Impide actualizaciones SQL de dueños anteriores; no cancela sus sends ya iniciados.
6. ¿Por qué no mantener lock durante Kafka? Bloquearía otros relays y alargaría transacciones por latencia o caída de red.
7. ¿Qué ocurre tras ack sin SENT? Lease vencido habilita otro envío de la misma identidad; Inbox deduplica.
8. ¿Un ack del consumidor es un offset durable? No necesariamente; throttled puede confirmarlo después.
9. ¿Outbox garantiza orden? No entre relays y reintentos; key conserva partición, no orden de publicación concurrente.
10. ¿Debezium quita la necesidad de Inbox? No; CDC también puede redeliverar tras recuperación.

Glosario: lease = posesión temporal recuperable; token = identidad de esa posesión;
claim = adquisición atómica; fencing = rechazo de un dueño viejo al actualizar;
Outbox = intención durable local; Inbox = identidad durable del consumo; CDC = captura
de cambios confirmados; WAL = registro de escritura PostgreSQL; backoff = demora entre intentos.

Ejercicio sin solución: introduce un segundo tipo de evento por venta con número de secuencia,
reproduce publicación invertida por dos relays y diseña cómo detectar el desorden sin borrar
historial ni atribuir a Kafka una transacción distribuida con PostgreSQL.
