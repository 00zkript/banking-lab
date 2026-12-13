# LAB 06 — Cotizaciones logísticas concurrentes

## Problema, contrato y límites

Consultar cinco proveedores HTTP simulados sin bloquear el event loop, mostrando secuencial,
Future, CompletableFuture y primera cotización válida. Dependencia00 PASS; skills
java-runtime-lab, banking-verification y learning-guide. No se usa DB, Kafka ni servicios externos.
Se agrega quarkus-rest-client-jackson administrado por BOM y Awaitility solo para tests.

POST `/api/lab06/quotes`, body completo:

```json
{"mode":"FUTURE","globalTimeoutMs":3000,"providers":[{"name":"ALPHA","delayMs":10,"fail":false},{"name":"BRAVO","delayMs":10,"fail":false},{"name":"CHARLIE","delayMs":10,"fail":false},{"name":"DELTA","delayMs":10,"fail":false},{"name":"ECHO","delayMs":10,"fail":false}]}
```

mode=SEQUENTIAL/FUTURE/COMPLETABLE/FIRST_VALID; exactamente cinco nombres distintos;
globalTimeoutMs1..3000, delayMs0..1000. Cada ruta GET `/api/lab06/providers/{name}?delayMs=10&fail=false`
representa un proveedor local; fail=true produce503; importes PEN10.00..14.00 por nombre.
Respuesta QuoteRun: mode, results, bestPrice, elapsedMillis, selectedProvider.
Cada ProviderResult tiene status SUCCESS/FAILED/TIMEOUT/CANCELLED, price o null,
startedMillis relativo al inicio, durationMillis y thread. -1/not-observed significa que
no se observó ese dato de una tarea pendiente, no una medición cero inventada.
200 si hay resultado válido;503 si todos fallan/expiran;400 para contrato inválido;
503 si se agota admisión o cola. FIRST_VALID selecciona el primer éxito concreto, no el mínimo
de todos los proveedores. Los otros modos seleccionan el precio mínimo entre éxitos recogidos.

Invariantes operativas: máximo2 solicitudes coordinadoras activas por instancia;
pool compartido10 threads, cola50; no un pool por request. Connect timeout500ms,
read timeout300ms del REST Client. Completable añade orTimeout350ms desde envío de tarea,
que incluye tiempo de cola. Deadline global acota la espera del coordinador.
Timeout/cancelación de Future no demuestra que el servidor remoto dejó de trabajar.

## Lectura de30/60/120 minutos

- 30: ProviderSpec/QuoteRequest/QuoteRun, REST y script smoke.
- 60: QuoteService sequential/futures/completable/call, configuración y timeline.
- 120: pruebas de primera válida, timeout global/llamada, operadores y diferencias con Promise.

```mermaid
flowchart LR
    HTTP[QuoteResource Blocking] --> S[QuoteService: Semaphore2]
    S --> EX[Pool compartido10 cola50]
    EX --> CLIENT[REST Client real]
    CLIENT --> P[5 rutas HTTP ProviderResource]
    P --> DELAY[DelaySimulator I/O sintética acotada]
    EX --> RESULT[Future / CompletableFuture / primer éxito]
```

## Archivos y métodos reales

`src/main/java/com/banking/lab06/`:

- ProviderName, QuoteMode, QuoteStatus: enums; demás contratos son records.
- DelaySimulator.waitForIo usa Thread.sleep para SIMULAR latencia, no para sincronizar tests.
  Rango validado; InterruptedException se propaga o restaura según el límite.
- ProviderResource.quote está @Blocking: la espera simulada corre en worker HTTP, no event loop.
  Devuelve ProviderQuote con serverThread para observación directa y falla503 si se solicita.
- ProviderClient.quote: interfaz @RegisterRestClient, @ApplicationScoped, @RestClient inyectado.
  Envía HTTP real a las rutas del proceso, no mock ni llamada directa a un método Java.
- application.properties: URL dev usa el puerto de la aplicación; test usa test-port8081.
  Si dev se arranca en8082, la expresión de configuración apunta a8082. Read/connect timeout
  del cliente son independientes del deadline del coordinador. No configura un proveedor prod real.
- QuoteService.run: valida cinco nombres únicos, admite por Semaphore, fija deadline absoluto,
  selecciona estrategia, agrega resultados y devuelve precio/proveedor seleccionado.
- sequential: envía una tarea y espera antes de enviar la siguiente; también usa Future para
  poder dejar de esperar al deadline aunque la llamada HTTP siga activa.
- futures: envía las cinco al pool, recoge cada Future con el mismo deadline restante y cancela
  pendientes. ExecutionException inesperada se propaga con causa, no como éxito vacío.
- completable: supplyAsync con executor EXPLÍCITO, orTimeout y handle para clasificar timeout;
  allOf espera conjunto; FIRST_VALID usa winner y contador de pendientes, ignora errores rápidos.
  Cuando ya hay ganador, otros resultados pendientes se reportan CANCELLED y se pide cancelación.
- call: captura WebApplicationException/ProcessingException como fallos de proveedor, distingue
  timeout de transporte e informa thread/tiempos. Validación de respuesta exige moneda/precio válido.
  Cierra Response de error. Errores de programación inesperados no se convierten en una cotización.
- close @PreDestroy: shutdownNow, espera acotada5s, conserva interrupción. isIdle es observación
  de test para Awaitility; no hay endpoint de administración del executor.
- QuoteResource.quote: convierte resultado sin éxitos a503, mantiene cuerpo observable sin stack.

`QuoteTest` hace llamadas reales contra los simuladores. Después de cada prueba Awaitility
espera hasta3s que terminen los workers; los tests son independientes y no usan sleeps para
ordenar carreras. `CompletableOperatorsTest` demuestra operadores con promesas completadas
sin usar common pool. Ningún EntityManager ni entidad JPA cruza a estos threads.

## Operadores, cancelación y Promise

supplyAsync ejecuta proveedor de valor; thenApply transforma el resultado sin crear otra
etapa async por sí solo; thenCompose aplana una operación que retorna otra etapa;
thenCombine combina dos resultados. allOf espera todas y devuelve Void; anyOf termina con
la PRIMERA completada, incluyendo error: el test lo demuestra con fallo rápido y éxito posterior.
Por ello FIRST_VALID tiene una condición explícita de éxito, no un anyOf ingenuo.

handle inspecciona valor/error; exceptionally solo recupera error; los ejemplos de test
muestran recuperación explícita con un fallback sintético, no ocultación de fallos del negocio.
orTimeout completa excepcionalmente la promesa: no obliga a interrumpir la llamada HTTP
subyacente. CompletableFuture.cancel tampoco garantiza interrumpir el supplier; se necesita
timeout de transporte y capacidad limitada. Future.cancel(true) solicita interrupción,
pero la librería de I/O debe cooperar. La simulación del servidor puede seguir hasta1s.

No se usa ForkJoinPool.commonPool para HTTP bloqueante. La cola y admisión evitan crecimiento
sin límite aun si el llamador deja de esperar. Un exceso devuelve503, no crea threads ilimitados.
`get(timeout)` es bloqueante y checked; join envuelve error en CompletionException y no aporta
timeout propio. No bloquear el event loop: los resources declaran @Blocking.

En Node/NestJS, Promise.then se compara con thenApply/Compose; Promise.all con allOf;
Promise.race con anyOf (incluye rechazo); Promise.any busca primer cumplimiento.
AbortController/cancelación depende del cliente HTTP: timeout de promesa no cancela por arte
el socket. En Laravel, Http::pool/Promise requieren timeouts/concurrencia explícitos; PHP
sin un cliente async no convierte llamadas secuenciales en concurrentes automáticamente.

## Timeline y medición

startedMillis/durationMillis/worker permiten observar solapamiento frente a secuencia.
elapsedMillis incluye preparación y agregación. Los delays son sintéticos; calentamiento
REST Client, scheduler y carga introducen variación. No se afirma speedup formal, ni que5
peticiones remotas reales tengan la misma distribución que esta simulación local.
Si se agota el deadline, el resultado representa solo lo observado a ese momento.

## Comandos, HTTP y debugger

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab06-smoke.sh
curl -i 'http://localhost:8082/api/lab06/providers/ALPHA?delayMs=5&fail=false'
```

La script tiene payloads completos para las estrategias, primera válida y timeout global503.
No hay SQL nuevo que inspeccionar: el datasource sigue existiendo por labs previos pero este
caso no lo usa. Debugger propuesto, no ejecutado: localhost5005, QuoteResource.quote ->
QuoteService.run -> call; observar nombre de thread y queue en debugger. No detener el event
loop ni interpretar un breakpoint prolongado como timeout normal del proveedor.

## Esperados y observados

Esperados:5 éxitos por estrategia normal; parcial4 éxitos/1 fallo; primera válida BRAVO cuando
es la única válida; global20ms con delay1000ms no tiene éxito; read timeout300ms observable;
fallo total devuelve503, contrato inválido400; workers lab06-quote-* y cierre acotado.
Observado: ./mvnw -B test y ./mvnw -B verify PASS41 tests,0 fallos/errores/omitidos,
jar generado. Se verificaron4 tests HTTP/transporte y2 de operadores además de regresión.
Timeline de verify con delay5ms: SEQUENTIAL60ms, inicios0/15/26/36/47ms;
FUTURE17ms, cinco inicios0ms; COMPLETABLE15ms, inicios0/0/0/0/1ms.
Threads lab06-quote-*; no common pool para HTTP. Las cifras son muestras locales,
no benchmark. Timeouts global y de transporte y fallo total503 PASS.
Logs /tmp/banking-lab06-test.log y /tmp/banking-lab06-verify.log; Failsafe conserva skipITs=true.

Smoke dev8082: PASS con `BASE_URL=http://localhost:8082 bash scripts/lab06-smoke.sh`.
SEQUENTIAL265ms (primer cliente frío189ms), FUTURE22ms, COMPLETABLE18ms con delay10ms;
primera válida BRAVO y deadline global503 confirmados. Un chequeo de readiness agotó sus
reintentos antes de terminar el arranque Maven; se esperó la confirmación de arranque y
el smoke pasó. Proceso dev propio detenido, infraestructura conservada.

## Alternativas y límites

Un cliente HTTP reactivo podría evitar threads bloqueados, pero este laboratorio es imperativo.
Un pool por request aumentaría threads bajo concurrencia; se elige uno por aplicación y se
cierra al finalizar CDI. La admisión es local, no una cuota distribuida. No se promete cancelar
procesamiento remoto ni exactly-once. No se implementa todavía virtual threads ni Kafka.
Glosario: deadline=instante máximo global; timeout=duración máxima de espera; carrier no se
usa aún; etapa=CompletionStage; parcial=solo resultados observados.

## Preguntas con respuestas

1. ¿anyOf busca primer éxito? No; un error rápido también lo completa.
2. ¿allOf devuelve lista? No; devuelve Void y se consultan etapas individuales.
3. ¿thenApply crea thread? No por sí solo; puede correr en el que completa la etapa.
4. ¿Compose y Combine son iguales? No; compose encadena async, combine une dos resultados.
5. ¿orTimeout cancela HTTP? No; completa la etapa, se necesita timeout del transporte.
6. ¿Por qué deadline absoluto? No se suman cinco timeouts globales al recoger Future.
7. ¿Por qué cola limitada? Evita retener trabajo ilimitado tras expiraciones.
8. ¿Por qué no common pool? I/O bloqueante puede ocupar recursos destinados a otras tareas.
9. ¿Un precio parcial es el más barato global? Solo entre éxitos recogidos, salvo FIRST_VALID.
10. ¿Qué significa -1 en timeline? Dato no observado, no una medida de duración negativa.

## Ejercicio sin solución

Añade cancelación cooperativa a un simulador usando un token por ejecución y compara con
solo cancelar la promesa. Diseña una prueba que distinga devolución rápida al llamador de
terminación real de la operación remota, sin usar sleeps como sincronización.
