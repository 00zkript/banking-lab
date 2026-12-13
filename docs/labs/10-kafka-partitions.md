# LAB10 — Distribución y orden de pedidos

## Problema y contrato CLI

Comparar1/3/5 consumers sobre3 particiones, hot key/sin key, pausa con lag y rebalance real.
Dependencia09 PASS; skills kafka-reliability, banking-verification, learning-guide.
No HTTP ni SQL nuevos: consumidores ligeros con threads propios, no otra aplicación/broker.
CLI dedicada: PartitionExperiment lab10.orders lab10-demo-IDENTIFICADOR; script genera prefijo
único y restringe reset a ese grupo después de detenerlo. Replica1, broker Compose existente.

Invariantes:1 consumer posee3 particiones;3 poseen1 cada uno;5 dejan2 ociosos; cada grupo
independiente recibe todo.30 mensajes con misma key conservan una partición y secuencia.
Sin key no se promete round-robin: particionador puede agrupar por batch/sticky/adaptativo.
El tráfico explícito por partición se etiqueta como tal, no como resultado de una key.

## Lectura30/60/120 minutos

- 30: script, snapshots y explicación de assignment/offset.
- 60: KafkaCluster.Worker, PartitionExperiment.exercise/recovery y PartitionTest.
- 120: CLI lag/reset, orden, retention/compaction y límites de replicación.

```mermaid
flowchart LR
    P[Productor: hot / null / partición explícita] --> T[lab10.orders:3 particiones]
    T --> G1[Grupo1 miembro:3 asignadas]
    T --> G3[Grupo3 miembros:1 cada uno]
    T --> G5[Grupo5 miembros:3 activos y2 ociosos]
```

## Archivos y métodos

`src/main/java/com/banking/lab10/KafkaCluster` es AutoCloseable; cada Worker crea y usa su
KafkaConsumer en un solo hilo. Solo wakeup cruza de hilo para detenerlo; subscribe/poll/
pause/resume/commit permanecen en el dueño. AdminClient consulta snapshots y lag.
Consumer protocol classic/RangeAssignor, auto.commit=false, earliest, session6s/heartbeat2s,
max.poll.interval30s; poll100ms. Commit después de observar batch; un rebalance que impida
commit se informa UNCOMMITTED_REBALANCE y siguiente poll reingresa, sin afirmar commit.
Los consumidores no producen efectos de negocio, solo observaciones en memoria.

snapshot devuelve estado y particiones por consumerId desde broker; lag suma endOffset menos
committedOffset, usando0 para particiones nuevas del fixture sin commit. records filtra por
prefijo único. publish espera ack de cada envío con timeout y reporta particiones reales de
RecordMetadata; producer acks=all con delivery5s/request2s.
await usa un scheduler100ms y deadline25s, propaga fallos; no usa sleeps para sincronizar.

PartitionExperiment.exercise espera estado Stable, compara idle, publica30 hot+30 null+
30 particionados explícitamente, verifica orden y lag0. recovery pausa todos manteniendo
poll/heartbeats, publica30 y observa lag>=30, reanuda y exige lag0. Retira un miembro del grupo3,
comprueba2 miembros/3 particiones estables, lo reincorpora y exige3 miembros sin idle/Stable.
main mantiene1/3/5 grupos simultáneos para capturas CLI y usa señales stdin para observar
lag pausado y luego cerrar. El wrapper timeout120s acota toda la ejecución CLI.

PartitionTest crea topic/grupos UUID en broker real, ejecuta casos y elimina solo sus recursos.
No usa mocks ni datos dev. Script lab10-partitions.sh crea lab10.orders con3 particiones,
lanza un JVM192MiB para todos los miembros y captura CLI antes de liberar/cerrar el hijo.
Después ejecuta reset-to-earliest únicamente en su grupo3 ya detenido. No modifica lab09.

## Qué significan las posiciones

assignment es propiedad de particiones por miembro del grupo; position es próxima posición
local del consumidor; committed offset es la próxima posición persistida para reiniciar.
Lag no es cantidad exacta de efectos SQL pendientes: mide distancia respecto al log.
Detener/reiniciar y rebalances pueden repetir registros sin commit. Un offset adelantado
puede perder trabajo; no adelantarlo antes de efectos durables. Inbox se aborda en11.

max.poll.interval limita tiempo entre polls de aplicación aunque el heartbeat funcione;
session.timeout detecta miembros sin heartbeat. La pausa aquí sigue haciendo poll y permite
observar backlog sin expulsión. Con procesamiento paralelo interno no basta aumentar threads:
respetar orden por partición, ack y offsets contiguos. KafkaConsumer no es thread-safe.

Retention elimina segmentos por política de tiempo/tamaño, no al consumir. Compaction conserva
el último valor por key a lo largo del proceso de limpieza, no es cola FIFO de eventos históricos.
No está habilitada como demostración aquí. auto.offset.reset solo decide sin offset válido;
reset explícito requiere grupo detenido y alcance claro. Cambiar número de particiones puede
cambiar partición de una key: no promete orden con eventos previos repartidos en el cambio.

ISR son réplicas sincronizadas; acks=all espera las requeridas por ISR/min.insync.replicas.
Con réplica1/ISR1 no hay failover, ni se fingió replicación en estos experimentos. Más consumers
que particiones no aumenta paralelismo de consumo de ese grupo. Distintos grupos son audiencias
independientes: la prueba/CLI los mantienen separados y cada uno avanza su committed offset.

## Comandos y debugger

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
bash scripts/lab10-partitions.sh
# Sustituir PREFIJO por el que anuncia el script:
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --members --verbose --group PREFIJO-5
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group PREFIJO-3
# Solo tras detener miembros de ese grupo propio:
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --group PREFIJO-3 --topic lab10.orders --reset-offsets --to-earliest --execute
```

El script captura paused-lag.txt, members-1/3/5.txt, lag-1/3/5.txt y reset/reset-lag.txt en
un directorio único target/lab10-*. Conserva topic y grupos demo para inspección; no elimina
datos locales. Debugger propuesto, no ejecutado: adjuntar al programa CLI con JDWP local,
breakpoint Worker.run tras poll; suspender prolongadamente altera max.poll.interval/assignment.
El harness ligero no usa CDI/JTA; el broker hace assignment. En Laravel/Horizon, workers de
misma cola compiten por jobs, no por particiones persistentes; NestJS Kafka comparte las
mismas reglas de group.id y offsets aunque el lenguaje use async.

## Esperados y observados

Primera suite ./mvnw -B test PASS48 tests,0 fallos/errores/omitidos. Observado1->3 particiones,
3->1 cada uno,5->2 idle; hot30 en partición1 y orden30/30. Null30 se agrupó en una partición
(distinta por caso), prueba de que no puede suponerse reparto uniforme por mensaje.
Lag pausado30 y recuperación0. Inspección detectó que el primer predicado de restart podía
aceptar PreparingRebalance; se reforzó para exigir Stable e idle0. También se hizo atómica
la observación de pause para no señalizar pausa antes de aplicarla. Un intento verify falló por import faltante de RebalanceInProgressException; se corrigió
y se agregó propagación de terminación inesperada del worker. ./mvnw -B clean verify
PASS48 tests,0 fallos/errores/omitidos, jar generado y restart Stable confirmado.
Primera CLI falló antes de reset por protocolo de un carácter que dejó parte de resume en
stdin; se cambió a readLine. CLI final PASS, grupo lab10-demo-1797146750-13831.
Archivos target/lab10-* y logs /tmp/banking-lab10-{test,verify,verify-clean,cli,cli-final}.log.
CLI confirmó5 miembros con particiones0/0/1/1/1, lag pausado10 por partición(total30),
lag0 tras recuperar y rebalance Stable. Tras cerrar todos, reset propio grupo3 a0 en3
particiones, sin miembros activos; lag final170/260/170 corresponde a600 registros retenidos
entre ambas demos. No se borró topic ni se alteraron offsets de otros grupos.

## Preguntas y respuestas

1. ¿Por qué2 ociosos con5? Solo3 particiones asignables a un miembro cada una dentro del grupo.
2. ¿Tres grupos reparten entre sí? No; cada grupo recibe el topic completo.
3. ¿Key garantiza orden global? Solo orden dentro de su partición estable.
4. ¿Sin key es round-robin obligatorio? No; depende de particionador/batching.
5. ¿Lag0 prueba efecto externo? No; mide offsets, puede haber ack prematuro.
6. ¿Pause evita heartbeats? No; seguimos haciendo poll.
7. ¿Qué pasa sin poll largo? Puede disparar rebalance por max.poll.interval.
8. ¿earliest ignora commits? No; usa commit válido si existe.
9. ¿Reset se puede hacer con grupo activo? Este flujo lo impide: solo propio y detenido.
10. ¿Tres particiones son tres réplicas? No; particionado y replicación son conceptos diferentes.

Ejercicio sin solución: copia el topic con más particiones, publica la misma key antes/después
sobre esa copia y explica qué garantía de orden debes redefinir al cambiar particionado.
