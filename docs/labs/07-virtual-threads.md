# LAB07 — Consultas masivas de envíos

## Problema y contrato

Comparar1000 esperas de I/O sintética con secuencial, pools10/50 y virtual thread por tarea,
con y sin Semaphore. Dependencia06 PASS; se reutiliza DelaySimulator, no se generan1000
peticiones contra un proveedor real. Skills java-runtime-lab, banking-verification, learning-guide.

POST `/api/lab07/run` solo dev/test (404 en modo normal), body completo:

```json
{"mode":"VIRTUAL_LIMITED","workload":"IO","tasks":1000,"delayMs":1,"limit":20,"failEvery":0}
```

mode=SEQUENTIAL/POOL_10/POOL_50/VIRTUAL/VIRTUAL_LIMITED; workload=IO/CPU;
tasks1..1000,delay0..5ms,limit1..100,failEvery0..1000. Una ejecución activa por instancia;
400 inválido,503 ocupado/interrumpido. IO espera sintética; CPU hace10000 pasos por tarea,
sin una latencia añadida. failEvery10 da100 errores sintéticos y900 éxitos para1000 tareas.
Respuesta: completed/successes/errors/maximumConcurrency/virtualTasks/checksum/
elapsedNanos/tasksPerSecond/requestVirtual. No dinero ni escrituras DB.

Invariantes: resultados completos y únicos; success+errors=tasks; checksum equivalente
entre estrategias para el mismo workload; máximo<=1/10/50/1000/limit según modo.
Cada Future se consulta; cancelación/ExecutionException se propagan, no cuentan como éxito.
Deadline15s y cierre5s. Este endpoint educativo puede crear un executor por experimento porque
solo se habilita en dev y admite uno; no es el patrón de pool por request del servicio HTTP06.

## Lectura30/60/120 minutos

- 30: contrato, ShipmentRequest/Result y smoke.
- 60: ShipmentExperiment.run, pruebas1000 tareas y mediciones.
- 120: PinningProbe, carrier/JMM/ThreadLocal y límites de proveedores/JDBC.

```mermaid
flowchart LR
    R[ShipmentResource RunOnVirtualThread] --> A[Semaphore de admisión1]
    A --> E[ShipmentExperiment: estrategia]
    E --> P[Pool1/10/50 o virtual por tarea]
    P --> S[Semaphore opcional]
    S --> IO[DelaySimulator o CPU acotada]
    IO --> F[Todos los Future y métricas]
```

## Archivos y métodos reales

`src/main/java/com/banking/lab07/ShipmentExperiment.run` crea executor según modo,
construye Callable por envío, mide activos con AtomicInteger y máximo con accumulateAndGet.
VIRTUAL usa Thread.ofVirtual().name(...).factory + newThreadPerTaskExecutor.
VIRTUAL_LIMITED adquiere Semaphore ANTES de incrementar activos y lo libera en finally.
CONTEXT es ThreadLocal: asigna contexto por tarea, verifica y remove en finally.
Cada Task lleva id/checksum/fallo/isVirtual; el coordinador comprueba IDs únicos y agrega
TODOS los Future de invokeAll con timeout. finally cancela/cierra executor de forma acotada.

ShipmentResource.run usa @RunOnVirtualThread compatible con este Quarkus/Java21;
requestVirtual observa el hilo real del handler. El guard LaunchMode evita exponer la carga
en producción. ShipmentRequest valida límites; ShipmentResult es record de observación.
PinningProbe.main es programa CLI aislado: duerme30ms manteniendo un monitor synchronized
para observar pinning Java21. No está conectado al endpoint normal.

Tests ShipmentTest realiza3 muestras de los5 modos con1000 tareas y verifica conservación,
límites y virtualTasks. El contraste CPU con fallos sigue verificando900/100 y checksum igual,
no espera que virtual sea más rápido. ShipmentHttpTest prueba handler virtual y límite1001->400.

## Java21: virtual, carrier y pinning

Un virtual thread sigue siendo Thread, pero el scheduler monta su ejecución sobre carrier
platform threads. Una espera compatible puede desmontarlo y liberar el carrier. No acelera
cómputo CPU ni aumenta capacidad del servidor remoto. isVirtual observa la clase de hilo;
el nombre no demuestra por sí solo que sea virtual. El test usa isVirtual real.

En Java21 mantener un monitor synchronized durante operación bloqueante puede fijar
(pin) el virtual al carrier. PinningProbe se ejecuta con -Djdk.tracePinnedThreads=full.
ReentrantLock suele permitir espera desmontable y evita ese caso concreto; no convertir
cualquier lock sin medir. El comportamiento de versiones JDK posteriores puede cambiar,
pero aquí se verifican Java21 y su runtime local.

ThreadLocal pertenece al virtual, no al carrier: miles de virtuales pueden multiplicar
objetos retenidos. remove en finally evita retención entre etapas/tareas de larga vida.
No guardar EntityManager ni entidades gestionadas allí. Semaphore limita acceso a un recurso
escaso; virtuales baratos no hacen infinitas conexiones JDBC ni cuotas de proveedor.
No se comparte contexto transaccional con los workers. El ThreadLocal es solo un String sintético.

Java aporta Thread.ofVirtual/isVirtual, executor, Future, Semaphore y ThreadLocal. Quarkus
solo adapta el handler con RunOnVirtualThread y validación/REST. En NestJS, async/await no
crea un hilo virtual Java; limita concurrencia de I/O con un pool/semaphore y usa workers
para CPU. En PHP/Laravel, pool HTTP y workers de cola son procesos/ejecución distintos;
no equivalen al scheduler de virtual threads ni sustituyen límites de DB.

## Comandos, diagnóstico y resultados

```bash
./mvnw -B test
./mvnw -B verify
java -Xms16m -Xmx32m -Djdk.tracePinnedThreads=full -cp target/classes com.banking.lab07.PinningProbe
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab07-smoke.sh
```

Sin SQL nuevo: son datos sintéticos en memoria. Debugger propuesto, no ejecutado:
localhost5005, ShipmentResource.run -> ShipmentExperiment.run -> lambda de tarea;
inspeccionar isVirtual, limit.availablePermits, active/maximum y CONTEXT antes del finally.
Un breakpoint suspende el experimento y altera tiempos; no presentarlo como benchmark.

Esperado1000 IO sin fallos: checksum500500,1000 resultados; límites correctos;
virtualTasks1000 solo en modos virtuales; handler requestVirtual=true.
Observado: ./mvnw -B test y ./mvnw -B verify PASS44 tests,0 fallos/errores/omitidos.
Tres muestras IO: secuencial1075..1084ms,max1; pool10~109ms,max10;
pool50~28..30ms,max50; virtual~7..10ms,max734..1000;
virtual limitado~58..60ms,max20. Todos1000 resultados/checksum500500.
CPU con errores: checksum22497750450000 y900 éxitos/100 errores en todos los modos;
virtual limitado fue más lento en la muestra(152ms), sin promesa de speedup.
PinningProbe ejecutado con timeout10s y heap32m: PASS, traza reason:MONITOR en
VirtualThread.parkNanos -> Thread.sleep -> PinningProbe.java:14, monitors:1.
Logs /tmp/banking-lab07-{test,verify,pinning}.log; jar generado y regresión PASS.
Failsafe conserva skipITs=true, HTTP integrado vía Surefire.

Smoke dev8082 PASS en los5 modos más CPU: handler requestVirtual=true en todos;
1000 IO completados/checksum500500; máximos1/10/50/295/20 respectivamente.
Duraciones de esa muestra:1100.01/109.62/30.48/15.57/58.61ms. La variación del máximo
virtual respecto al test es normal: sin límite no significa todos simultáneos por obligación.
Proceso propio detenido. Script sin datos persistentes que limpiar.

## Alternativas y límites

Comparación no formal: Thread.sleep aproxima latencia, no conexiones, DNS, TLS, backpressure
ni distribución real de un proveedor. throughput=tasks/tiempo total, incluye setup/cierre
según medición; tres muestras muestran variación, no prueba estadística. CPU no espera I/O,
por lo que virtual no promete mejora. Conexiones y cuotas deben acotarse por separado.
Glosario: carrier=hilo portador; pinning=carrier retenido; throughput=tareas/segundo;
Semaphore=permisos acotados; virtual=Thread administrado por runtime.

## Preguntas con respuestas

1. ¿Virtual es async no bloqueante? Puede usar estilo bloqueante con desmontaje, no es la misma API.
2. ¿Mil virtuales hacen mil conexiones seguras? No; aplicar límites JDBC/proveedor.
3. ¿Por qué isVirtual? El nombre no garantiza tipo real de hilo.
4. ¿Por qué Semaphore antes del contador? Mide concurrencia dentro del recurso protegido.
5. ¿Virtual acelera CPU? No por sí solo; la CPU física sigue limitada.
6. ¿Por qué remove ThreadLocal? Evita retener contexto/objetos durante vida del hilo.
7. ¿Dónde ocurre pinning aquí? Solo en PinningProbe con monitor y sleep Java21.
8. ¿Por qué tres muestras? Observar variación; siguen sin ser benchmark formal.
9. ¿Se comprobaron todos Future? Sí; invokeAll retorna todos y cada resultado/fallo se recoge.
10. ¿Por qué endpoint dev? La carga y las variantes son enseñanza, no un API productivo de envíos.

## Ejercicio sin solución

Cambia el límite de20 a5 manteniendo1000 virtuales y explica por qué el máximo dentro del
recurso debe caer aunque sigan existiendo1000 tareas. Añade un recurso con cuota separada
sin compartir un EntityManager entre hilos y diseña su prueba determinista.
