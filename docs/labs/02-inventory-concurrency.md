# LAB 02 — Inventario concurrente

## Problema, contrato y límites

Reservar 100 veces una unidad de un inventario de 10, sin tocar el catálogo.
Dependencia 01 PASS. Se usa `lab02_inventory`, UUID por ejecución y Flyway V2 inmutable.
No hay eventos Kafka ni entidades compartidas con el catálogo.

POST `/api/lab02/run`, Content-Type application/json:

```json
{"variant":"CONDITIONAL","attempts":100,"initialStock":10,"quantity":1,"maxRetries":20}
```

Respuesta RunResult: runId, variant, attempts, successes, insufficientStock, conflicts,
remainingStock, elapsedMillis. HTTP 400 si cantidades fuera de límites o falta variant;
503 si ya existe ejecución en esa instancia o se interrumpe; NAIVE solo dev/test (404 en prod).
Límites: attempts 1..100, stock 0..100, quantity 1..100, maxRetries 1..20.
El límite de admisión por instancia es un Semaphore(1), no un lock distribuido.
Es un endpoint educativo, no una reserva de negocio reutilizable por clientes externos.

Invariante correcta: stock final = inicial - éxitos*cantidad >=0;
intentos = éxitos + insuficientes + conflictos. Para el escenario 100/10/1 con 20 reintentos:
10 éxitos, 90 insuficientes, 0 conflictos, stock 0.
NAIVE debe romper la conservación: 100 éxitos, stock 9, por actualizaciones perdidas.
No se habilita esta demostración incorrecta en producción.

## Diseño y transacciones

```mermaid
flowchart LR
    R[InventoryResource] --> RUN[InventoryRunner: Semaphore + Executor]
    RUN --> L[LocalInventory: naive / monitor / lock / CAS]
    RUN --> RETRY[OptimisticRetry]
    RETRY --> TX[InventoryTransactions: REQUIRES_NEW]
    RUN --> TX
    TX --> DB[(lab02_inventory: stock y version)]
```

Cada ejecución inicializa una fila. Variantes JVM reservan solo sobre estado de esa ejecución
y guardan el resultado final para inspección. Variantes DB reservan sobre esa fila desde
transacciones independientes: cada llamada a InventoryTransactions atraviesa CDI y REQUIRES_NEW.
No se pasa entidad ni EntityManager entre hilos. Cada entidad se carga dentro de la transacción.
Límite por transacción 5s; espera global de Future 30s; terminación del executor hasta 5s.
Las filas dev se conservan como evidencia. Los tests eliminan exclusivamente sus UUID.
La inicialización y la lectura/almacenamiento final son transacciones distintas, no una reserva global.

## Lectura de 30/60/120 minutos

- 30: API, script smoke y LocalInventoryTest; ejecutar carrera ingenua y comparar CAS.
- 60: InventoryRunner, InventoryTransactions, InventoryTest y consulta SQL.
- 120: conflicto optimista forzado, dos procesos Java y comparación JMM/DB; ejercicio final.

## Archivos y métodos reales

Bajo `src/main/java/com/banking/lab02/`:

- `RunRequest`, `RunResult`, `Variant`, `Outcome`: contratos records/enums.
- `Inventory`/`InventoryRepository`: entidad @Version y repositorio Panache; migración
  `src/main/resources/db/migration/V2__lab02_inventory.sql` con CHECK stock>=0.
- `LocalInventory.reserve`: selecciona variante. naive lee volatile y espera CyclicBarrier
  antes de escribir; synchronizedReserve protege check+decrement con monitor;
  lockedReserve usa lockInterruptibly y unlock en finally; casReserve repite compareAndSet.
- `InventoryTransactions.initialize`, `reserve`, `remaining`, `storeLocalResult`: límites CDI
  transaccionales. reserve usa @Version, PESSIMISTIC_WRITE o UPDATE condicional real.
- `OptimisticRetry.execute`: recibe una operación que inicia transacción nueva; reconoce
  OptimisticLockException incluso envuelta. Solo reintenta ese conflicto y lo limita.
  Agotamiento produce CONFLICT, nunca se presenta como stock insuficiente.
- `InventoryRunner.run`: valida/admite ejecución, crea executor, lanza Callable con señal
  CountDownLatch, recoge TODOS los Future con deadline y agrega resultados. Si una tarea falla,
  no inventa éxito parcial: propaga error con causa. Interrupción restaura el flag.
- `InventoryResource.run`: expone el contrato; no tiene @Transactional envolviendo los hilos.

Tests en `src/test/java/com/banking/lab02/`:
LocalInventoryTest demuestra carrera determinista, conservación JVM y límite de retry con
fallo sintético. InventoryTest prueba DB real, HTTP, límites, rollback optimista y dos JVM.
`optimisticConflictIsRealAndFailedTransactionRollsBack` fuerza lectura de la misma versión
con barrera en dos transacciones; exactamente una confirma, stock 0/version 1.
`InventoryProcessProbe.main` es un programa aislado de test, ejecutado por dos procesos Java
con el driver JDBC, no dos objetos que simulan procesos. Cada hijo intenta 50 UPDATE sobre
el mismo UUID; ambos esperan una señal stdin tras anunciar READY; el total debe ser 10.
Los hijos tienen timeout SQL y el padre limita Future/process.waitFor y destruye hijos vivos.

## Thread, memoria y atomicidad

Thread ejecuta código en un hilo; Runnable no devuelve valor; Callable devuelve Outcome y
puede lanzar errores comprobados. ExecutorService administra threads; Future devuelve el
resultado o propaga ExecutionException. Future.get con timeout evita esperar indefinidamente.
CountDownLatch es una señal de inicio de una sola vez; CyclicBarrier coordina lectores para
reproducir la carrera sin sleeps. En NAIVE el pool tiene tantos threads como participantes:
un pool menor bloquearía a las primeras tareas y las restantes nunca llegarían a la barrera.
Las variantes correctas usan hasta 16 threads, dentro del pool JDBC local habitual.

volatile establece visibilidad/orden según el Java Memory Model, pero check y decremento
siguen siendo operaciones distintas. Monitor synchronized y ReentrantLock crean exclusión
mutua y relaciones happens-before dentro de esa JVM. CAS compara y cambia atómicamente;
si otro cambió el valor, se vuelve a leer y comprobar stock. Ninguna de esas tres técnicas
coordina memoria en JVM independientes. No se atribuyen cifras de rendimiento a elapsedMillis:
se observa duración de una ejecución con infraestructura y carga concretas, no benchmark.

## SQL y comparación entre instancias

PESSIMISTIC_WRITE obtiene bloqueo de fila (equivalente conceptual a SELECT FOR UPDATE),
comprueba stock y escribe antes de commit. OPTIMISTIC usa @Version: UPDATE condicionado a
versión leída; si ya cambió, rollback y retry en una transacción NUEVA. Reintentar dentro de
una transacción abortada conservaría un estado inválido. CONDITIONAL usa exactamente:

```sql
UPDATE lab02_inventory SET stock = stock - :quantity, version = version + 1
WHERE id = :id AND stock >= :quantity;
```

Una fila actualizada significa éxito; cero, insuficiencia para el UUID existente de la ejecución.
PostgreSQL vuelve a evaluar la condición después de esperar un escritor concurrente en
Read Committed; el constraint añade defensa. Estas garantías coordinan sesiones/procesos
sobre la misma fila y servidor. La prueba de dos JVM verifica esa frontera para CONDITIONAL.
No equivale a probar un clúster PostgreSQL distribuido ni varias réplicas HTTP desplegadas.

| Variante | Una JVM, mismo estado | JVM distintas con mismo stock DB |
|---|---|---|
| NAIVE | Incorrecta, demostración | Incorrecta |
| synchronized / ReentrantLock / CAS | Correcta para ese estado compartido | No coordinan procesos |
| @Version + retry | Correcta, posible CONFLICT acotado | Coordina por versión DB |
| PESSIMISTIC_WRITE | Correcta, espera lock DB | Coordina por fila DB |
| UPDATE condicional | Correcta | Verificada con dos JVM reales |

## Java/Quarkus, Laravel y NestJS

Los hilos, locks, CAS, Future y barreras son Java puro. CDI/JTA/@Version/Panache son framework.
`DB::transaction` + `lockForUpdate` de Laravel se compara con el servicio transaccional y
PESSIMISTIC_WRITE. `Cache::lock` solo coordina procesos si usa un backend compartido y exige
gestión de expiración/propietario; no sustituye una transacción SQL multioperación.
En NestJS, concurrencia async no significa transacción ni evita carreras entre procesos;
se necesita transacción/lock/query condicional del ORM/driver. Un lock en memoria de un
provider NestJS tampoco coordina varios workers.

## Comandos, inspección y debugger

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
# Otra terminal:
BASE_URL=http://localhost:8082 bash scripts/lab02-smoke.sh
curl -i -H 'Content-Type: application/json' -d '{"variant":"OPTIMISTIC","attempts":100,"initialStock":10,"quantity":1,"maxRetries":20}' http://localhost:8082/api/lab02/run
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT id,stock,version FROM lab02_inventory ORDER BY id'
```

Breakpoint propuesto (no ejecutado): debugger localhost:5005, InventoryRunner.run ->
InventoryTransactions.reserve. Para versión, detener dos tareas después de cargar la entidad;
para no romper timeouts, preferir inspeccionar el test de barrera con timeouts ajustados solo
localmente. SQL logging temporal: -Dquarkus.hibernate-orm.log.sql=true. Nunca modificar V2
una vez aplicada. El script usa curl con --max-time y jq, y verifica las siete variantes.

## Esperados y observados

Esperado: variantes correctas 10/90/0, stock0; NAIVE 100 éxitos/stock9; conflicto real
1 commit/1 rollback; dos JVM comparten 10 éxitos totales; HTTP inválido400.
Primera ejecución `./mvnw -B test`: PASS, 14 tests (8 anteriores +6 inventario),
sin fallos/errores/omitidos. Aún no incluía la prueba adicional de procesos independientes.
`./mvnw -B verify`: PASS, 15 tests, 0 fallos/errores/omitidos; jar generado.
La prueba adicional ejecutó dos JVM independientes con 50 intentos cada una y verificó
10 éxitos totales/stock0. Failsafe conserva skipITs=true; integraciones corrieron en Surefire.
`BASE_URL=http://localhost:8082 bash scripts/lab02-smoke.sh`: PASS para las siete variantes.
Correctas 10 éxitos/90 insuficientes/0 conflictos/stock0. NAIVE 100 éxitos/stock9.
SQL confirmó 7 filas: seis saldos0 y uno9; versiones10 en variantes DB,1 en locales
por persistencia final del resultado. Ejecución CONDITIONAL 9a4e9ce4-6b15-4081-b05d-72994bfc77ef.
Duraciones observadas de esta ejecución: synchronized217ms, lock14ms, CAS13ms,
optimistic244ms, pessimistic231ms, conditional113ms. No son una comparación de rendimiento
válida por calentamiento, orden y carga no controlados. Proceso propio dev detenido.
Logs: /tmp/banking-lab02-test.log y /tmp/banking-lab02-verify.log.

## Alternativas y límites

No se usa una tabla del catálogo para un experimento destructivo. Locks JVM sirven para
estado local; el control de stock compartido debe vivir en DB. Optimismo evita bloquear
lectores, pero bajo contención requiere reintentos y puede agotarse. Pessimism bloquea más;
UPDATE condicional es simple para una fila y una regla, no reemplaza una venta multilínea.
El test sintético de retry mide clasificación y límite; el test DB prueba el conflicto real.

## Glosario y preguntas

CAS: compare-and-set; JMM: modelo de memoria Java; conflicto: versión obsoleta;
monitor: exclusión intrínseca; latch: señal; barrier: encuentro; retry: nuevo intento.

1. ¿Por qué volatile no basta? Lectura/comprobación/escritura no forman una operación atómica.
2. ¿Por qué barrera? Reproduce determinísticamente que todos leyeron el mismo saldo.
3. ¿Puede usarse un pool pequeño en NAIVE? No: la barrera necesita todos sus participantes.
4. ¿Por qué recoger todos los Future? Un fallo en un worker debe llegar al llamador.
5. ¿Qué protege synchronized? Solo código que usa el mismo monitor en la misma JVM.
6. ¿Qué hace @Version? Detecta escritura desde una versión obsoleta y aborta esa transacción.
7. ¿Por qué REQUIRES_NEW? Cada intento debe cargar estado nuevo en una transacción sana.
8. ¿CONFLICT equivale a sin stock? No: el agotamiento no demuestra falta de stock.
9. ¿Cómo se verifican varias JVM? Dos procesos Java/JDBC reservan sobre el mismo UUID.
10. ¿Un lock de caché sustituye commit SQL? No; coordinación y atomicidad persistente son límites distintos.

## Ejercicio sin solución

Ejecuta el caso 100/10/1 con maxRetries=1 y repite. Explica por qué los conflictos pueden variar
sin violar stock>=0 y cómo cambia la interpretación de insuficientes frente a conflictos.
Diseña una métrica de reintentos sin llamarla benchmark.
