# LAB13 — Transferencias bancarias integradas

## Problema y lectura de 30/60/120 minutos

Dependencias02/03/04/11/12 PASS. Este spec integra sus garantías en tablas propias lab13,
sin modificar comportamiento ni datos mutables anteriores. Skills banking-architecture,
quarkus-persistence, kafka-reliability, banking-verification y learning-guide.

- 30 minutos: dominio ledger/domain, contrato REST y scripts13.
- 60 minutos: BankingService.execute, PostgresLedger, V8 y BankRelay/BankOutbox.
- 120 minutos: RecordNotification, dispatcher/proveedor, BankingTest/ProviderTest y fallos.

Una transferencia debe conservar dinero incluso con solicitudes concurrentes, reintentos
HTTP, Kafka apagado o notificaciones lentas. La transacción que mueve dinero termina antes
de esperar Kafka o al proveedor. La intención de ambos efectos queda durable.

## Arquitectura y límites

```mermaid
flowchart LR
    REST[ledger.adapter.BankingResource] --> APP[ledger.application.BankingService]
    APP --> DOMAIN[ledger.domain: Account Money BankCommand]
    APP --> LP[ledger.port.Ledger]
    LP --> PG[ledger.adapter.PostgresLedger]
    APP --> EP[ledger.port.BankEvents]
    EP --> OB[events.adapter.BankOutbox]
    RELAY[events.application.BankRelay] --> QUEUE[events.port.PublicationQueue]
    QUEUE --> OB
    RELAY --> PUB[events.port.EventPublisher]
    PUB --> KAFKA[events.adapter.KafkaBankPublisher]
    KAFKA --> TOPIC[lab13.operations]
    TOPIC --> CON[notifications.adapter.BankConsumer]
    CON --> IN[notifications.application.RecordNotification]
    IN --> NQ[notifications.port.NotificationQueue]
    NQ --> NS[notifications.adapter.PostgresNotifications]
    DISP[notifications.application.NotificationDispatcher] --> NQ
    DISP --> NP[notifications.port.NotificationProvider]
    NP --> ADAPTER[notifications.adapter.ResilientProviderAdapter]
    ADAPTER --> SIM[notifications.adapter.SimulatedProvider]
```

El dominio solo importa Java. Las interfaces de puertos usan records, Money y eventos
Java puros. Aplicación usa CDI/JTA/scheduler para delimitar ejecución; adaptadores conocen
JPA, Panache, JSON, REST, SmallRye Kafka o Fault Tolerance. No se construye BankingService
con new: CDI debe aplicar la transacción. No hay microservicios artificiales.

```mermaid
sequenceDiagram
    participant H as HTTP
    participant B as BankingService
    participant P as PostgreSQL
    participant R as Relay
    participant K as Kafka
    participant C as Inbox consumidor
    participant N as Dispatcher/proveedor
    H->>B: transferencia + cliente/clave
    B->>P: claim idempotente + locks ordenados
    B->>P: saldos + operación + débito/crédito + Outbox
    P-->>B: commit SQL
    B-->>H: 201 Receipt
    R->>P: claim corto + lease/token
    R->>K: publicar fuera de SQL
    K-->>R: ack productor
    R->>P: SENT condicionado por token vigente
    K->>C: evento, posible redelivery
    C->>P: Inbox + notificación pendiente, commit
    C-->>K: ack lógico; offset throttled posterior
    N->>P: claim de notificación, commit
    N->>N: proveedor simulado con FT, fuera de SQL
    N->>P: DELIVERED o PENDING con backoff
```

## Contratos e invariantes

Base `/api/lab13`. Las cuentas comienzan en0.00 PEN. Todos los importes de operación
son positivos, máximo12 enteros y2 decimales, sin redondear precisión extra; se normaliza
a escala2. Saldos no negativos y hasta20 enteros. Depósito crea dinero simulado dentro del
sistema y retiro lo extrae; una transferencia conserva la suma entre las dos cuentas.
Se registran cantidades históricas y saldo posterior, nunca se borra el historial por negocio.

| Método/ruta | Entrada | Respuesta |
|---|---|---|
| POST /accounts | {owner} no vacío,max100 | 201 Account,Location,UUID,saldo0 |
| GET /accounts/{id} | UUID | Account actual o404 |
| POST /accounts/{id}/deposits | {amount,currency} | 201 Receipt |
| POST /accounts/{id}/withdrawals | {amount,currency} | 201 Receipt o409 sin saldo |
| POST /transfers | {sourceId,targetId,amount,currency} | 201 Receipt |
| GET /accounts/{id}/history?limit=20 | limit1..100 | movimientos recientes,fecha/UUID descendentes |
| GET /reports | sin body | saldos,depósitos,retiros,transferencias,neto,reconciled |
| GET /events/{eventId} | UUID | Outbox estado/intentos/lastError o404 |
| GET /events/{eventId}/notification | UUID | estado/intentos/lastError o404 |
| POST /experiments/provider | {eventId,delayMs,failures} | solo dev/test;200/503 con attempts |

Las tres mutaciones monetarias requieren X-Client-Id `[A-Za-z0-9_-]{1,64}` y
Idempotency-Key `[A-Za-z0-9_.:-]{1,128}`. Son identificadores del laboratorio, no autenticación.
La identidad de operación incluye DEPOSIT/WITHDRAWAL/TRANSFER. Mismo cliente/tipo/clave y
hash canónico devuelve el Receipt persistido,201 y `Idempotency-Replayed:true`; payload
distinto409. Amount1 y1.00 producen el mismo hash. Claves sin vencimiento ni reciclado.
El replay contiene saldos históricos de ese resultado, no los actuales.

Crear cuentas no es idempotente ni admite saldo inicial: no introduce dinero sin un movimiento.
Errores400 para contrato inválido/moneda/precisión/cuentas iguales,404 para cuenta ausente,
409 para saldo insuficiente o clave conflictiva. Operación rechazada revierte el claim,
por lo que puede reintentarse después de corregir la falta de saldo. No se devuelve un
éxito financiero condicionado al estado del proveedor de notificaciones.

## Recorrido de código y transacciones

`ledger/domain/Money.java` valida PEN y escala; `Account` es inmutable y devuelve otro
Account al debitar/acreditar. No tiene annotations de Hibernate ni accede a red/SQL.
`BankCommand` valida dirección y cuentas distintas, produce hash SHA-256 canónico y un
SortedSet UUID. Esa colección determina el mismo orden de locks para A→B y B→A.

`ledger/adapter/BankingResource.java` construye comandos desde DTO validados. El caso de
uso `BankingService.execute` confirma REQUIRED por CDI. Primero obtiene claim idempotente;
si gana, bloquea todas las cuentas antes de alterar el saldo. Calcula ambos resultados
con dominio puro, persiste saldos, Receipt/operación/movimientos y añade evento a Outbox.
Una excepción después del append revierte todo, incluso flush y claim.

`ledger/adapter/PostgresLedger.java` implementa Ledger y PanacheRepositoryBase<AccountRow,UUID>.
AccountRow es adaptador JPA separado del dominio. INSERT ON CONFLICT del claim hace esperar
a solicitudes duplicadas hasta commit o rollback del dueño. Si hay replay, carga la respuesta
JSON original. Los locks PESSIMISTIC_WRITE usan EntityManager del contexto de cada hilo;
no se comparten entidades ni sesiones entre los100 workers de las pruebas.

```java
for (UUID id : command.accountIds()) accounts.put(id, ledger.account(id, true));
Account source = command.sourceId() == null ? null : accounts.get(command.sourceId()).debit(command.money());
Account target = command.targetId() == null ? null : accounts.get(command.targetId()).credit(command.money());
```

El orden de los locks evita la inversión A/B; no se usa synchronized como protección entre
instancias. Débito y crédito permanecen en la misma transacción, sin REQUIRES_NEW por pierna.
`Receipt` identifica operación y evento con UUID, importe PEN, timestamp UTC y saldos finales.

`V8__lab13_banking.sql` agrega cuentas, operaciones, movimientos, claims, Outbox, Inbox,
notificaciones y recibos del proveedor. PK/FK/CHECK protegen integridad básica. Una transferencia
genera dos movimientos con suma0; depósitos/retiros uno. No se editaron migraciones previas.

`PostgresLedger.report` usa una sola sentencia SQL para un snapshot Read Committed coherente:
saldo agregado=depósitos−retiros, neto de movimientos TRANSFER=0 y saldo de cada cuenta igual
a la suma de sus movimientos. `reconciled` exige las tres comprobaciones. No reconstruye saldos
desde Kafka y no depende del orden de notificaciones. Historial usa límite acotado, sin borrar
ni exponer entidades JPA. El reporte es global al lab, no por cliente.

`events/adapter/BankOutbox.append` exige MANDATORY para compartir la transacción del dinero.
`claim`/`finish` usan REQUIRES_NEW: SKIP LOCKED, lease15s, token nuevo y reloj PostgreSQL.
BankRelay publica mediante EventPublisher/KafkaBankPublisher fuera de SQL; finish condiciona
id/estado/token/lease vigente. Hasta5 envíos por tick1s; backoff1/2/4/8/16/32/60s durable,
sin descartar automáticamente intenciones. Una caída tras ack antes de SENT puede repetir.
Gateway compartido conserva acks=all, productor idempotente y esperas acotadas.

Eventos IntegrationEvent versión1, type DepositCompleted/WithdrawalCompleted/TransferCompleted,
aggregateId=operationId,key=operationId,amount/currency,occurredAtUTC y correlationId=operationId.
No contienen datos de titular. Mismo eventId en cada reenvío. Una clave por operación no
promete orden entre distintas operaciones de una cuenta ni entre relays concurrentes.

`notifications/adapter/BankConsumer` valida tipo/schema y llama al caso de uso transaccional
RecordNotification.accept: Inbox UNIQUE(consumer_id,event_id) y trabajo pendiente se confirman
juntos. El ack lógico POST_PROCESSING ocurre tras retorno CDI; commit-strategy throttled
puede persistir offset después. failure-strategy dead-letter-queue conserva entradas fallidas
en lab13.dlq para diagnóstico. No se llama al proveedor dentro de esa transacción.

`NotificationDispatcher` reclama otro lease corto y llama al puerto NotificationProvider
fuera de SQL. PostgresNotifications.finish marca DELIVERED o programa PENDING con backoff,
condicionado por token/lease. El estado de notificación nunca modifica saldos.
Refactor del spec14: ResilientProviderAdapter traduce las excepciones SmallRye al error
Unavailable del puerto; SimulatedProvider conserva las protecciones. La aplicación ya no
importa FaultToleranceException. El contrato monetario y las transacciones permanecen iguales.

## Proveedor simulado y tolerancia a fallos

`notifications/adapter/SimulatedProvider.deliver` se invoca por proxy CDI con la extensión
smallrye-fault-tolerance del BOM4.0.2. Se comprobó la API en la
[guía oficial de Quarkus](https://quarkus.io/guides/smallrye-fault-tolerance/) y se validó
compilando y ejecutando las anotaciones; no se invoca ningún servicio externo.

| Protección | Configuración | Alcance |
|---|---|---|
| Timeout | 500ms por intento | interrumpe la espera cooperativa del simulador |
| Retry | hasta2 reintentos,10ms,jitter0,maxDuration2000ms | recupera fallo transitorio; aborta circuito abierto/Bulkhead |
| CircuitBreaker | ventana6 intentos,falla≥50%,delay1000ms,1 éxito en half-open | compartido por proveedor/instancia |
| Bulkhead | 2 invocaciones síncronas activas | rechaza tercera; sin cola síncrona |

El recibo del proveedor se inserta en ProviderReceipts con REQUIRES_NEW y UNIQUE(event_id),
simulando una dependencia que acepta idempotencia. Si el proveedor confirma y cae el dispatcher
antes de DELIVERED, el reenvío no duplica el recibo. Es una garantía explícita del simulador:
un proveedor real sin idempotencia podría duplicar efectos pese a Outbox/Inbox locales.
Timeout no demuestra que un efecto remoto se canceló. No hay rollback distribuido.

Planes dev/test: hasta100 eventIds,delay0..2000ms y0..3 fallos. Un gate con CountDownLatch
solo se usa desde tests para observar Bulkhead sin sleeps de sincronización. Los métodos de
fallo rechazan LaunchMode.NORMAL; el flujo normal no lee banderas del payload de negocio.
El endpoint de experimentos genera solo recibos sintéticos del proveedor, nunca operaciones
financieras. Los fallos de delivery quedan pendientes para reintento durable.

## Java, frameworks y límites contables

Java aporta BigDecimal, records inmutables, UUID/Instant, hash canónico y colecciones ordenadas.
CDI/JTA convierte el caso de uso en unidad SQL; JPA administra locks/entidades y PostgreSQL
arbitra unicidad. Kafka ofrece log/redelivery; SmallRye administra ack, offsets y protecciones FT.
Ninguno convierte automáticamente PostgreSQL y el proveedor en una sola transacción.

Laravel DB::transaction debe abarcar claim y ambas piernas, con lockForUpdate en el mismo
orden. afterCommit sin intención durable conserva una ventana de pérdida. NestJS con
TypeORM/Prisma requiere el mismo contexto transaccional y locks SQL; un provider singleton
o Promise no coordina varias instancias. En ambos casos el proveedor debe recibir la misma
clave de idempotencia al reintentar un resultado incierto.

Este ledger es deliberadamente simplificado: las transferencias balancean dos piernas;
depósitos/retiros representan una contraparte externa implícita. No existe libro mayor
de doble partida completo, cuentas de liquidación, interés, comisiones, tipo de cambio,
conciliación bancaria externa ni corrección por asientos compensatorios implementada.
Los CHECK no impiden por sí solos que una escritura SQL manual rompa la conservación;
la transacción del caso de uso y las pruebas establecen esa garantía de aplicación.

Si varias instituciones o servicios participaran, una Saga necesitaría estados durables,
idempotencia, reintentos y compensaciones de negocio explícitas; no equivale a rollback ACID.
Aquí la transferencia cabe en una DB y usa ACID. Fallar una notificación no exige devolver
el dinero. Se explica Saga, sin microservicios ni coordinador distribuido instalado.

## Comandos, SQL y debugger

```bash
bash scripts/up.sh
bash scripts/lab09-topics.sh
bash scripts/lab11-topics.sh
bash scripts/lab12-topics.sh
bash scripts/lab13-topics.sh
./mvnw -B test -Dtest=BankDomainTest,BankingTest,ProviderTest
./mvnw -B verify
./mvnw -B quarkus:dev -Ddebug=false -Dquarkus.http.port=8082
# En otra terminal; outage detiene/restaura el broker existente, fuera de las suites:
BASE_URL=http://localhost:8082 bash scripts/lab13-smoke.sh
BASE_URL=http://localhost:8082 bash scripts/lab13-smoke.sh --outage
```

El script crea dos cuentas, deposita100, retira10 y transfiere25. Repite transferencia con
la misma clave y exige el mismo Receipt; espera notificación y comprueba saldos65/25,
historial, conciliación, movimientos y recibo único SQL. --outage confirma transferencia
con Kafka apagado y observa error persistido antes de restaurarlo con trap de recuperación.

Ejemplo reproducible de depósito y prueba de proveedor, con payload completo:

```bash
account=$(curl --fail-with-body -sS -H 'Content-Type: application/json' -d '{"owner":"Synthetic demo"}' http://localhost:8082/api/lab13/accounts | jq -er '.id')
curl --fail-with-body --max-time 10 -H 'Content-Type: application/json' -H 'X-Client-Id: demo' -H 'Idempotency-Key: deposit-1' -d '{"amount":"100.00","currency":"PEN"}' "http://localhost:8082/api/lab13/accounts/$account/deposits"
curl -sS --max-time 5 -w '\nHTTP %{http_code}\n' -H 'Content-Type: application/json' -d '{"eventId":"33333333-3333-4333-8333-333333333333","delayMs":1500,"failures":0}' http://localhost:8082/api/lab13/experiments/provider
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT id,owner,balance FROM lab13_accounts; SELECT kind,amount,source_id,target_id FROM lab13_operations; SELECT operation_id,sum(delta) FROM lab13_movements GROUP BY operation_id; SELECT id,state,attempts,last_error FROM lab13_outbox; SELECT event_id,state,attempts,last_error FROM lab13_notifications'
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group lab13-inbox
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic lab13.operations --from-beginning --max-messages 3 --timeout-ms 10000 --property print.key=true
```

Esperado del probe lento:503,delivered=false y hasta3 intentos; circuito abierto puede rechazar
antes de invocar el simulador. No usar un UUID de un trabajo real pendiente para esta prueba.

Debugger propuesto: BankingService.execute tras claim y tras locks; inspeccionar antes de
record/append y forzar excepción exterior en test. Luego seguir BankRelay.deliver tras ack
y antes de finish, y RecordNotification antes de commit. Una pausa larga puede vencer leases:
no equivale a demostrar que Kafka publicó una sola vez.

## Pruebas y resultados

BankDomainTest valida importes, inmutabilidad, conservación y hash/dirección. BankingTest
ejecuta HTTP/SQL reales y100 workers con latch/Future.get acotados:10/90 retiros de1 sobre10,
100 transferencias inversas con saldo suficiente y100 duplicados con una operación.
Verifica rollback de ambas piernas/claim/Outbox, errores HTTP, Inbox atómico, dos envíos
Kafka sin doble dinero/notificación y proveedor lento con recuperación durable.
ProviderTest ejercita retry real, timeout, circuito abierto/half-open y Bulkhead con gates.
No usa mocks para garantías SQL/Kafka/FT ni sleeps como barreras de tests.

Resultados preliminares: compilación/paquete PASS. Primera suite focal falló7 assertions por
comparar JSON0.0 con Integer0; se cambió a BigDecimal y tracking antes de assertions, y se
limpiaron7 fixtures propias sin operaciones. Segunda suite:8 bancarios y3 puros PASS;
un error de espera de CircuitBreaker se corrigió ignorando explícitamente su excepción
durante la ventana de recuperación. ProviderTest corregido PASS4/0/0/0. Se añadió guard con
long y regresión de importe exponencial extremo para rechazarlo antes de normalizar escala.

Verificación final del2026-12-13: `./mvnw -B verify` PASS74 tests/0 fallos/0 errores/0 omitidos
y BUILD SUCCESS. Se repitió tras el guard de precisión, nuevamente PASS74/0/0/0. Son59 pruebas
anteriores y15 nuevas; integración real en Surefire, Failsafe conserva skipITs=true.

Smoke normal PASS: operación `61f1c41e-c47e-4e2d-b513-96d180e358e6`, evento
`81300c6b-01af-45f1-8ec3-a120b34f12e4`,SENT1,DELIVERED1,un recibo y saldos65/25.
Outage real PASS: operación `53fe16a1-f90e-4998-87e9-4b729fd1e134`, evento
`3ef1a245-40a4-4a2b-b62e-245b2bedaaf4`. Con Kafka apagado quedó PENDING/intentos1/
lastError persistido; tras arrancarlo,SENT/intentos4 y DELIVERED/intento1,un recibo y
movimientos−25/+25. El replay devolvió exactamente el Receipt original.

Proveedor lento por HTTP:503,delivered=false,attempts3. Un intento durante live reload
agotó curl6s con HTTP000; el reintento con aplicación lista confirmó el resultado esperado.
En ese live reload Quarkus registró una tarea de scheduler ejecutada después de cerrar
EntityManagerFactory. El nuevo arranque recuperó el flujo; la inspección final confirmó
todos los trabajos completados. Ese error de ciclo de vida no se cuenta como envío exitoso.
El spec14 añadió Scheduled.ApplicationNotRunning como predicado de los schedulers12/13
para evitar nuevos ticks durante startup/shutdown;la evidencia de cierre corregido está
en la guía14. Los leases siguen cubriendo un trabajo ya iniciado que quede abandonado.
Entrada `invalid-bank-spec13-fixture` produjo DLQ con INVALID_JSON y offset original3.
Grupo lab13-inbox terminó en current7/end7/lag0. SQL final:6 Outbox SENT,6 notificaciones
DELIVERED,6 recibos;4 cuentas,total180.00=200.00 depósitos−20.00 retiros,2 transferencias,
neto0 y reconciled=true. No quedan trabajos de estas fixtures pendientes.

banking_test mostró cero cuentas/operaciones/Outbox/notificaciones/recibos después de limpiar;
Flyway8 success=true. Kafka/PostgreSQL healthy, proceso Quarkus propio detenido y fixtures
dev conservadas. Sintaxis scripts13 y git diff --check PASS. Debugger, CI remoto y muerte
de JVM: NOT RUN; ventanas de duplicado se construyeron con efectos reales y omisión de
confirmación local. No se instalaron servicios externos ni se ejecutó spec14.
Logs `/tmp/banking-lab13-*.log`, reportes `target/surefire-reports`; parte de consola TTY
permanece en captura de sesión.

## Preguntas con respuestas

1. ¿Por qué abrir con cero? Cada entrada monetaria posterior queda auditada como depósito.
2. ¿Qué conserva una transferencia? La suma de ambos saldos y la suma0 de sus dos movimientos.
3. ¿Por qué locks ordenados? Evitan que A→B y B→A se esperen tomando recursos en orden inverso.
4. ¿Por qué claim antes del lock? Duplicados se serializan por clave antes de debitar otra vez.
5. ¿Replay recalcula saldos? No; devuelve Receipt histórico. GET cuenta muestra el saldo actual.
6. ¿Kafka caído revierte dinero? No; negocio e intención Outbox ya confirmaron juntos.
7. ¿Inbox garantiza un envío externo único? Solo con la garantía adicional de idempotencia del proveedor.
8. ¿Timeout significa que no se envió? No; puede haber resultado incierto y se conserva la misma identidad al reintentar.
9. ¿Bulkhead sustituye CircuitBreaker? No; uno limita concurrencia, el otro rechaza temporalmente una dependencia fallida.
10. ¿Por qué no Saga aquí? Ambas piernas están en una DB; ACID basta. Notificación es un efecto posterior recuperable.

Glosario: pierna = débito/crédito de una operación; conciliación = comparación de saldos
y movimientos; claim = adquisición de identidad/trabajo; lease = posesión temporal;
fencing = rechazo de dueño obsoleto; bulkhead = límite de concurrencia; half-open = prueba
de recuperación del circuito; Saga = coordinación de pasos y compensaciones de negocio.

Ejercicio sin solución: diseña una reversa de transferencia mediante una nueva operación
auditable e idempotente, sin borrar movimientos y con saldo suficiente en la cuenta que
debe devolver. Explica cómo impedir dos reversas y qué ocurre si su notificación falla.
