# LAB09 — Pedidos asíncronos con Kafka

## Problema y contrato

Guardar pedido y comparar notificación/estadísticas/auditoría secuenciales con tres grupos
Kafka independientes. Dependencia00 PASS; skills kafka-reliability, quarkus-persistence,
banking-verification, learning-guide. Reutiliza el broker Compose, sin microservicios nuevos.

POST `/api/lab09/orders?mode=SYNC|KAFKA`, Content-Type application/json:

```json
{"customerId":"UUID-REAL","amount":"50.00"}
```

SYNC responde201 tras tres efectos locales; KAFKA responde202 tras ack de publicación,
NO tras consumo. Default KAFKA. UUID obligatorio, importe PEN>0,12 enteros/2 decimales;
400 inválido. Error/timeout de publicación503 avisa que pedido quedó guardado y publicación
puede ser incierta. No hay idempotencia de creación aquí: repetir POST puede crear otro pedido.
Respuesta OrderCreated: eventId, type=OrderCreated, version=1, orderId, customerId, amount,
occurredAt UTC, correlationId. Key Kafka=orderId. No se crea un evento por cada grupo.

Dual write deliberado: SQL confirma antes de publish. Un fallo entre ambos deja pedido sin
evento; un ack perdido puede dejar publicación incierta. No se afirma atomicidad SQL/Kafka.
Outbox queda pendiente para el spec12; Inbox/deduplicación para el11. Este spec09 no los implementa.

## Lectura30/60/120 minutos

- 30: contratos, OrderResource y scripts topics/smoke.
- 60: OrderTransactions/Service/Publisher/Consumers/Effects y configuración.
- 120: OrderTest, CLI grupos/offsets y ventana dual write.

```mermaid
flowchart LR
    R[OrderResource] --> TX[OrderTransactions: commit SQL]
    TX --> O[(lab09_orders)]
    R --> S[OrderService]
    S -->|SYNC| E[3 efectos secuenciales]
    S -->|KAFKA| P[Emitter Record key orderId]
    P --> K[lab09.orders:3 particiones]
    K --> N[grupo notification]
    K --> ST[grupo statistics]
    K --> A[grupo audit: Outgoing interno audit-work]
    N --> DB[(lab09_effects)]
    ST --> DB
    A --> DB
```

## Archivos, métodos y garantías

`src/main/java/com/banking/lab09/`: OrderRequest/OrderCreated records, Order entidad,
OrderStore repositorio Panache. OrderTransactions.create @Transactional persiste y devuelve
evento con IDs nuevos/Instant micros. OrderService.create NO envuelve publicación en SQL:
invoca transacción y después efectos SYNC o publisher con espera6s. Cada efecto tiene su
propia transacción; no se promete que tres efectos externos/locales sean un único commit.

OrderCodec usa JsonMapper3 para String JSON. OrderPublisher.publish inyecta
@Channel("orders-out") Emitter<Record<String,String>>; send devuelve CompletionStage<Void>.
Record mantiene key y value; StringSerializer explícito evita depender de inferencia POJO.
Ack de ese stage confirma broker según acks=all, no una transacción del consumidor.

OrderConsumers usa @Incoming independientes y @Blocking para SQL/esperas. Auditoría tiene
@Incoming("orders-audit")/@Outgoing("audit-work"): decode transforma hacia un canal interno,
luego audit consume y guarda. @Outgoing aquí no crea otro topic ni otro broker.
OrderEffects.record guarda efecto por rol con10ms de latencia sintética configurada y acotada0..100.
Esos10ms son implementación de la simulación, no sincronización de tests.

V5__lab09_orders.sql define tablas aisladas y FK efectos->pedido. No hay UNIQUE consumidor/eventId:
una redelivery puede duplicar efectos; se enseña esa limitación antes de Inbox.
El ack de entrada ocurre después del método y commit de OrderEffects. commit-strategy=throttled,
enable.auto.commit=false; el offset Kafka puede confirmarse después del ack local.
failure-strategy=fail detiene el canal ante error; todavía no hay retry/DLQ en este spec.

application.properties configura bootstrap local, Dev Services Kafka desactivado, serializers,
canales, topic y tres group.id distintos. auto.offset.reset=earliest solo aplica si no existe
offset confirmado. acks=all con réplica1/ISR1 significa un broker: no prueba alta disponibilidad.

## Tests e infraestructura

OrderTest usa KafkaTestResource global: AdminClient crea topic UUID con3 particiones y grupos
UUID por ejecución, luego elimina exclusivamente esos recursos tras cerrar Quarkus.
Admin default.api.timeout.ms10s >=request.timeout.ms5s. No toca topic/grupos dev.
Pruebas: tres efectos SQL con roles distintos; consumidor Kafka real comprueba key y JSON
completo; HTTP SYNC/validación; ventana dual write persiste pedido sin publicar ni efectos.
La pérdida del proceso en esa ventana es simulada omitiendo publish, no deteniendo el host.
Awaitility espera efectos con timeout15s, sin sleeps. JDBC usa banking_test.

## Comandos, CLI y debugger

```bash
bash scripts/up.sh
bash scripts/lab09-topics.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab09-smoke.sh
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic lab09.orders
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group lab09-notification
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group lab09-statistics
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group lab09-audit
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic lab09.orders --from-beginning --max-messages 1 --timeout-ms 10000 --property print.key=true --property print.partition=true
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT order_id,consumer_name,count(*),sum(amount) FROM lab09_effects GROUP BY order_id,consumer_name ORDER BY order_id,consumer_name'
```

Script topics crea explícitamente con replication-factor1; no activa auto-create.
Smoke mide tiempos HTTP con curl y muestra IDs; completar HTTP202 no afirma que SQL efectos
ya esté disponible: inspección CLI/SQL y tests observan consumo por separado.
Debugger propuesto, no ejecutado: localhost5005, OrderResource.create -> OrderTransactions.create
(commit al salir CDI) -> OrderPublisher.publish; breakpoint OrderConsumers.notify -> OrderEffects.record.
Inspeccionar CompletionStage y distinguir instante ack broker de commit de efecto.

## Java/framework y equivalencias

Java aporta records, UUID, Instant, BigDecimal y CompletionStage; Jakarta/CDI/JTA gestionan
servicios/transacciones; SmallRye Messaging conecta canales; Kafka aporta particiones, offsets y grupos.
Horizon/Laravel ejecuta jobs de una cola con workers competidores; tres grupos Kafka sobre un topic
reciben cada uno todos los eventos. Para tres efectos en Horizon normalmente despacharías tres
jobs/colas; no equivale a tres workers del mismo grupo Kafka, que reparten particiones.
NestJS transport Kafka también requiere group.id/serialización/commit explícitos; un emit/Promise
resuelto no demuestra que todos los consumers confirmaron sus DB.

## Esperados y observados

Esperado: un evento Kafka crea3 efectos, uno por grupo; JSON/key correctos; SYNC3 efectos
antes de responder; separación dev/test; pedido sin evento demuestra dual write.
Topic dev creado:3 particiones, replication-factor1, líder1, réplicas1,ISR1.
Primera suite FAIL de arranque por AdminClient timeout incompatible:47 tests,1 error y33 omitidos;
no cuenta como aceptación. Se fijó request.timeout.ms5s y limpieza solo si se creó topic.
Segundo intento47 tests con1 error: observador Awaitility accedía JPA sin contexto en su hilo;
se abrió QuarkusTransaction propia para cada observación. Final ./mvnw -B verify PASS47 tests,
0 fallos/errores/omitidos; tres grupos/efectos, key/JSON y dual write PASS; jar generado.
Logs /tmp/banking-lab09-test.log, /tmp/banking-lab09-test-final.log y /tmp/banking-lab09-verify.log.
No se desactivaron tests. Failsafe conserva skipITs=true; integraciones reales en Surefire.

Smoke dev8082 PASS: SYNC0.485625s y KAFKA0.092528s, muestras con calentamiento distinto,
no benchmark. SQL confirmó6 filas:3 roles por cada pedido50.00. Pedido Kafka
 d015470c-0ba4-4ce3-b385-fc2dd4f04ec7, evento20670dd4-17b4-46f8-83cb-c81f272d58f5.
Console consumer mostró partición0 y key=orderId con JSON correcto. CLI de los3 grupos:
partición0 current-offset1/end1/lag0; particiones vacías sin offset confirmado(-).
Se observaron2 miembros por grupo porque el proceso dev preexistente8080 también participa;
no se detuvo ni se creó otro broker. Proceso propio8082 detenido tras capturar evidencia.

## Límites, preguntas y ejercicio

No hay réplica de broker ni exactly-once; consumidor puede repetir efectos. Retención Kafka no
es retención DB. Ack broker es distinto de ack de procesamiento y committed offset.
Glosario: group=audiencia; partition=unidad de orden/paralelismo; offset=posición;
ISR=réplicas sincronizadas; dual write=dos sistemas sin commit común.

1. ¿Por qué3 grupos? Cada efecto necesita recibir el evento completo.
2. ¿Tres consumers mismo grupo reciben todos? No; reparten particiones.
3. ¿Qué garantiza la key? Misma key se enruta estable mientras no cambie particionado.
4. ¿Ack de Emitter significa DB consumida? No, solo publicación confirmada según productor.
5. ¿Por qué Blocking? Los efectos usan JDBC y espera sintética, no deben ocupar event loop.
6. ¿Outgoing crea siempre Kafka? No; audit-work es un canal interno.
7. ¿Qué pasa al caer antes de publish? Pedido confirmado sin evento; demostrado por test.
8. ¿acks=all con una réplica es HA? No; todos significa el único ISR del laboratorio.
9. ¿earliest relee siempre todo? No, solo sin offset válido confirmado.
10. ¿Dónde está la deduplicación? Pendiente del11, no se atribuye al09.

Ejercicio sin solución: publica dos veces el mismo OrderCreated en un topic de copia aislado,
predice efectos y explica por qué cambiar group.id puede volver a procesar historial.
