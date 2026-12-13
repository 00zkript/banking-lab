# LAB11 — Consumo confiable

## Problema y contrato

Un evento puede volver a entregarse tras confirmar SQL pero antes de confirmar offset.
Inbox y efecto deben confirmarse juntos. Dependencias09/04 PASS;10 verificado. Skills
kafka-reliability, quarkus-persistence, banking-verification, learning-guide.

Topic lab11.events y DLQ lab11.dlq,1 partición cada uno; grupo lab11-inbox, identidad de efecto
lab11-effects. Contrato IntegrationEvent de shared: eventId/type/version1/aggregateId/amount/
currencyPEN/occurredAt UTC/correlationId. OrderRecorded adapta el concepto del pedido09;
no cambia el schema OrderCreated09 ni consume su topic. Importe>=0, máximo20 enteros/2 decimales.
Tipos no vacíos y versión soportada1; payload inválido va a DLQ, no a un efecto parcial.

POST `/api/lab11/events` solo dev/test, Content-Type text/plain, X-Event-Key obligatorio,
body JSON crudo o deliberadamente inválido;202 con partition/offset confirma publicación.
POST `/api/lab11/replay` solo dev/test, JSON `{event:{...},reason:"motivo"}` valida schema,
guarda auditoría y publica preservando eventId;202. Raw ingress limitado10k caracteres;
replay requiere motivo1..256. Sin recursos financieros externos ni emails reales.

## Lectura30/60/120 minutos

- 30: IntegrationEvent/EventCodec, API y script de topics/smoke.
- 60: InboxService, ReliableConsumer.process/commit y V6.
- 120: reinicio/ventana commit-ack, pérdida ack temprano, DLQ/replay y pruebas.

```mermaid
flowchart LR
    K[lab11.events] --> C[Consumidor manual: max.poll.records1]
    C --> V[Validar JSON/schema]
    V --> TX[Inbox claim + efecto: transacción SQL]
    TX --> COMMIT[Commit SQL]
    COMMIT --> ACK[commitSync offset+1]
    V -->|Permanente| DLQ[Publicar DLQ y esperar ack]
    DLQ --> ACK
```

## Archivos y métodos reales

shared/IntegrationEvent record puro; EventCodec.decode valida schema y convierte Jackson3
inválido a InvalidEvent. KafkaGateway mantiene un productor compartido, acks=all/idempotence,
request1s/delivery3s/max.block2s y espera4s; publica también failure-reason en DLQ. Su ack
sigue sin representar efectos SQL. PublishFailed se traduce a503 sin stack por mapper.

InboxService.apply @Transactional usa INSERT ON CONFLICT por consumer_id/event_id;
si gana, INSERT efecto en la MISMA transacción. Duplicate devuelvefalse sin otro efecto.
V6__lab11_inbox.sql define PK compuesta y FK efecto->Inbox; también tabla de replays.
No se comparte una entidad o Session entre hilos: el EntityManager CDI proxy obtiene sesión
transaccional del hilo de cada invocación. Un fallo antes de commit revierte ambos INSERT.

ReliableConsumer posee KafkaConsumer en un hilo y solo wakeup se llama desde control externo.
start/stop son ciclo de vida real; StartupEvent y PreDestroy los usan. Configura
`enable.auto.commit=false`, earliest, max.poll.records1, max.poll.interval30s,
session6s/heartbeat2s. process espera retorno CDI de Inbox (commit ya realizado) ANTES de
commitSync del offset siguiente. Esto hace visible la ventana entre sistemas.

Retry acotado3 intenta cada vez una transacción nueva; reconoce fallos SQL08/40 y fixtures
transitorias. Backoff10/20ms usa espera cooperativa; interrupción termina y se propaga.
JSON/schema permanente va directo a DLQ; agotamiento va con RETRIES_EXHAUSTED. Solo tras ack
DLQ confirma entrada. Si no puede publicar DLQ, no avanza offset y el fallo queda observable;
se requiere reiniciar/recuperar consumidor, no se inventa un resultado exitoso.

Hooks arm/clear limitados100 fixtures y dev/test: BEFORE_SQL_TWICE, BEFORE_SQL_ALWAYS,
AFTER_COMMIT_CRASH y EARLY_ACK_CRASH. No se ponen banderas de fallo en eventos de negocio.
El hook de crash cierra realmente el consumidor; restart crea otro KafkaConsumer sobre
el mismo grupo/offset. ready expone error de worker, no oculta una terminación inesperada.

ReplayAudit confirma auditoría antes de enviar: audit y publicación son dos efectos separados,
no una garantía exactamente-una-publicación. Repetir replay conserva eventId e Inbox evita
doble efecto local. No se borra ni se modifica la DLQ original automáticamente.

El orden esencial de `ReliableConsumer.process` es:

```java
inbox.apply(event); // El interceptor CDI confirma SQL antes de devolver el control.
commit(owned, record); // Confirma offset + 1 mediante commitSync.
```

Invertir estas líneas abre la pérdida mostrada por EARLY_ACK_CRASH. Poner ambos métodos
en una transacción JTA no vuelve transaccional al cliente Kafka manual: SQL y offsets
siguen teniendo commits independientes. El UNIQUE decide si corresponde crear el efecto;
una consulta previa sin ese claim permitiría una carrera entre consumidores.

## Qué se prueba

ReliabilityTest con PostgreSQL/broker reales y topic/grupos UUID:

- Duplicado +2 fallos antes de SQL: tercer intento confirma y segundo envío no duplica.
- Crash después de commit: efecto1, offset aún anterior; reinicio redelivera, Inbox evita efecto2.
- Ack temprano +crash: offset avanzado sin efecto; marcador posterior tras reinicio prueba pérdida.
- JSON inválido, versión2 y3 fallos transitorios: DLQ con motivo, sin efecto; replay corregido
  version1 preserva identidad y deja una auditoría/efecto.
- Rollback exterior después de Inbox.apply: no queda Inbox ni efecto; posterior publicación funciona.

Awaitility observa SQL con transacción propia por hilo. No se usan sleeps de sincronización.
La latencia de backoff es parte de la implementación, no una barrera probabilística de test.

## Ack, offsets y garantías

En09 SmallRye usa commit-strategy=throttled/failure-strategy=fail y ack lógico tras callback;
el offset puede persistirse después. En11 se elige explícitamente consumidor manual y commitSync
para observar esa frontera, no se atribuyen esas configuraciones al bucle manual.
At-most-once (ack temprano) pierde trabajo; at-least-once (ack posterior) puede repetir;
Inbox logra un efecto local por identidad del consumidor+eventId. No significa entrega
exactamente una vez en toda la red ni efecto externo exactamente una vez.
Transacciones Kafka pueden agrupar registros/offsets Kafka, pero no incluyen SQL PostgreSQL
local automáticamente. Idempotence del productor no deduplica dos sends lógicos del mismo evento.

## Comandos, SQL y debugger

```bash
bash scripts/lab09-topics.sh
bash scripts/lab11-topics.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab11-smoke.sh
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group lab11-inbox
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic lab11.dlq --from-beginning --max-messages 1 --timeout-ms 10000 --property print.headers=true
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT consumer_id,event_id FROM lab11_inbox; SELECT event_id,event_type,amount FROM lab11_effects; SELECT event_id,reason FROM lab11_replays'
```

Payload completo de replay para una fixture propia; reemplazar eventId por el de la entrada
que se diagnosticó si se quiere reprocesar esa identidad:

```bash
curl --fail-with-body --max-time 10 -H 'Content-Type: application/json' \
  -d '{"event":{"eventId":"11111111-1111-4111-8111-111111111111","type":"OrderRecorded","version":1,"aggregateId":"22222222-2222-4222-8222-222222222222","amount":"5.00","currency":"PEN","occurredAt":"2026-12-13T12:00:00Z","correlationId":"33333333-3333-4333-8333-333333333333"},"reason":"Fixture corregida tras diagnosticar version incompatible"}' \
  http://localhost:8082/api/lab11/replay
```

Debugger propuesto, no ejecutado: process -> InboxService.apply -> commit; inspeccionar el
momento de retorno CDI y luego commitSync. Pausar no equivale a un crash; la prueba sí cierra
el cliente y reinicia desde committed offset. No resetear grupos de otros labs para forzar replay.

Java aporta records/Atomic/futures/wakeup; CDI/JTA aporta SQL común; Kafka aporta redelivery y
offsets. Laravel/Horizon requiere deduplicación durable junto a efectos, no solo job uniqueness
en caché. NestJS Kafka también puede confirmar offset antes de terminar una Promise si se
configura incorrectamente; el lenguaje no sustituye el límite transaccional.

Alternativas: SmallRye con ack posterior al trabajo y commit throttled permite delegar el
bucle y la gestión del grupo, pero exige entender la separación entre ack lógico y offset
durable. Una transacción Kafka sirve para consume-transform-produce dentro de Kafka;
no incluye este efecto PostgreSQL. No se implementa Outbox en este spec.

Glosario: Inbox = registro durable de identidades procesadas; DLQ = topic para entradas
fallidas; replay = nueva publicación diagnosticada; lag = diferencia entre final del log
y offset confirmado; backoff = espera entre intentos; ack = confirmación cuyo alcance
depende de si proviene del productor, del framework o del commit de offsets.

## Esperados y observados

Esperado: duplicado efecto1; transient3 intentos; crash commit/ack redelivery sin doble efecto;
ack temprano efecto0 tras restart;3 clases de error DLQ; replay auditado efecto1.
Primer test FAIL de arranque: default vacío de config extra-topics se convertía en ausencia
requerida; se corrigió a Optional<String>.53 tests/1 error/38 omitidos, no aceptación.
Verificación final del 2026-12-13: `./mvnw -B verify` PASS,53 tests/0 fallos/0 errores/
0 omitidos y BUILD SUCCESS. ReliabilityTest aporta5 pruebas con PostgreSQL/broker reales;
Failsafe conserva skipITs=true y no se afirma prueba del jar por Failsafe.

Smoke dev8082 PASS: eventId `a8097e51-12a6-48f2-9778-11052697c7a8` enviado dos veces,
SQL confirmó1 Inbox y1 efecto5.00. CLI grupo lab11-inbox: partición0,current-offset3,
log-end-offset3,lag0. DLQ mostró `failure-reason:INVALID_JSON` junto a
`invalid-json-a8097e51-12a6-48f2-9778-11052697c7a8`. Se leyó hasta timeout5s para
identificar esta fixture:1 mensaje, TimeoutException final del lector y exit0.

Intentos dev/curl restringidos fallaron por resolución del hostname y permisos socket;
el arranque autorizado final con TTY respondió en8082. La primera consulta readiness
se anticipó al arranque y devolvió conexión rechazada; smoke posterior PASS.
Proceso propio detenido; infraestructura, topics y fixtures dev conservados.
Logs `/tmp/banking-lab11-verify.log` y `/tmp/banking-lab11-dev*.log`, reportes en
`target/surefire-reports`; parte de la consola dev TTY está en captura de sesión.
Debugger, caída global del broker y CI remoto: NOT RUN. Los reinicios probados son del
cliente consumidor real, no una terminación de toda la JVM ni una caída del broker.

## Preguntas y respuestas

1. ¿Por qué clave consumidor+evento? Dos consumidores lógicos pueden necesitar efectos independientes.
2. ¿Qué pasa si Inbox confirma sin efecto? Se perdería trabajo; la FK/tx y rollback test lo evitan.
3. ¿Commit SQL confirma offset? No; son sistemas separados.
4. ¿Por qué puede redeliverar tras efecto? Crash antes de commitSync conserva offset anterior.
5. ¿Por qué ack temprano pierde? No hay registro pendiente al reiniciar aunque SQL no ocurrió.
6. ¿DLQ antes o después de commit entrada? Publicar/confirmar DLQ primero.
7. ¿Retry infinito? No;3 intentos y DLQ para no bloquear partición para siempre.
8. ¿Corregir versión cambia eventId? No; replay conserva identidad para proteger efectos previos.
9. ¿Kafka TX cubre PostgreSQL? No automáticamente; Inbox/Outbox resuelven límites distintos.
10. ¿La DLQ es papelera? No; requiere motivo, diagnóstico y replay controlado/auditado.

Ejercicio sin solución: agrega un segundo consumidor lógico con otro consumer_id en una copia,
publica duplicados y predice cuántos efectos independientes habrá y qué unique necesitas.
