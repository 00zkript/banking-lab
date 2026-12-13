# LAB 04 — Ventas y pagos idempotentes

## Problema y continuidad

Si el cliente pierde la respuesta después del commit, repetir una venta no debe repetir el
descuento ni el pago simulado. Dependencia 03 PASS; skills quarkus-persistence,
banking-verification y learning-guide. Continuidad explícita: este lab envuelve SaleService
y tablas lab03; añade lab04_claims y lab04_payments. Se conserva el contrato normal del lab03
(no idempotente). No comparte tablas con demos lab02 ni cambia el catálogo.

## Contrato e invariantes

POST `/api/lab04/sales`, Content-Type application/json; headers obligatorios:
X-Client-Id `[A-Za-z0-9_-]{1,64}`, Idempotency-Key `[A-Za-z0-9_.:-]{1,128}`.
Body SaleRequest del lab03, por ejemplo tras importar un producto:

```json
{"lines":[{"productId":"UUID-REAL","quantity":1}]}
```

201 con CheckoutView `{sale:{...},paymentId:UUID}` y Location al GET de lab03.
Replay: mismo 201 y cuerpo exacto persistido, header Idempotency-Replayed=true.
Misma clave/payload semánticamente igual: una venta, un pago y un descuento.
Misma clave/payload distinto:409. Headers/body inválidos:400. Stock insuficiente:409 y
claim revertido. Namespace: cliente+operación CREATE_SALE+clave, no clave global.
Precio y total vienen de la venta, no de datos monetarios arbitrarios del cliente.

TTL24h: vencida ->409 y solicitar clave nueva. No se borra ni reutiliza automáticamente
una clave vieja, porque podría repetir un efecto confirmado. La retención histórica requiere
política de archivado futura; borrar claims no es parte de este lab. Replay devuelve la
respuesta ORIGINAL, aunque después se cancele la venta por el endpoint normal.

## Lectura de 30/60/120 minutos

- 30: contrato, CheckoutResource, CheckoutView y script smoke.
- 60: CanonicalSale, CheckoutService y V4; ejecutar replay/conflicto.
- 120: CheckoutTest de100 solicitudes, rollback, TTL y comparación de race en memoria.

```mermaid
flowchart LR
    R[CheckoutResource] --> T[CheckoutService REQUIRED]
    T --> C[INSERT claim ON CONFLICT]
    C -->|Ganador| S[SaleService REQUIRED: misma transacción]
    S --> P[Pago local simulado]
    P --> SAVE[Guardar JSON en claim]
    C -->|Existe| READ[Validar hash/TTL y leer JSON original]
    SAVE --> COMMIT[Commit común]
```

## Archivos y métodos

`src/main/java/com/banking/lab04/CanonicalSale.hash` consolida cantidad por UUID con TreeMap,
ordena y genera `sale-v1` + pares UUID:cantidad. SHA-256 usa UTF-8 y HexFormat; no depende del
orden JSON ni del orden de líneas, ni usa hashCode de Java. IDs distintos o cantidades distintas
cambian el hash; dos representaciones con líneas repetidas equivalentes dan el mismo hash.

`CheckoutService.checkout` valida, calcula hash e intenta INSERT ON CONFLICT DO NOTHING.
PostgreSQL espera al dueño concurrente del índice único: si este confirma, el perdedor ve
el claim; si revierte, el siguiente puede reclamar. El ganador llama SaleService.create,
inserta un pago CAPTURED local y persiste el JSON completo con JsonMapper de Jackson3,
que es el provisto por este BOM Quarkus4. Todas las escrituras usan el mismo EntityManager
transaccional y REQUIRED. No queda un claim confirmado sin resultado por el flujo correcto.

`CheckoutResult` lleva body persistido y flag replay al resource; `CheckoutView` es el contrato
serializado. `CheckoutResource.checkout` devuelve el String JSON original sin recalcularlo.
`V4__lab04_idempotency.sql` define PK compuesta, FK a venta y pago único por venta.
Se usa SQL nativo aquí porque ON CONFLICT es el mecanismo específico que se quiere demostrar.

Integración compartida justificada: se movió el timeout10s del annotation de SaleService
al default del transaction manager en application.properties. Se inspeccionó el interceptor
Quarkus local: cambiar @TransactionConfiguration al entrar en un método que ya participa en
transacción puede fallar. REQUIRED ahora se une al checkout o al test externo de rollback;
no cambia los efectos de los endpoints previos y la regresión los ejecuta de nuevo.
InventoryTransactions mantiene REQUIRES_NEW/timeout5s en sus transacciones independientes.

## Pruebas y variantes incorrectas aisladas

`src/test/java/com/banking/lab04/CheckoutTest.java`:

- hundredConcurrentRequestsCommitOneSaleAndOnePayment:100 threads esperan latch, hacen
  HTTP con la misma clave y comparan TODOS los bodies; verifica una venta/pago y stock9.
- rollbackReleasesClaimSaleAndPaymentAndRetryCanSucceed: rollback exterior después de
  todos los efectos revierte claim, venta, movimientos y pago; siguiente intento puede ganar.
- lostResponseCanBeReplayedAndCanonicalPayloadsMatch: se descarta la respuesta del primer
  commit y se repite HTTP con representación equivalente de líneas; mismo body, sin descuento
  adicional. Es simulación de pérdida en el llamador, no una falla real de la red.
- invalidHeadersAndInsufficientStockDoNotLeaveClaims: no persiste un claim fallido.
- clientsHaveIndependentKeyNamespaces: misma clave para dos clientes crea ventas independientes.

IdempotencyComparisonTest es Java puro: sin protección100 efectos; exists/efecto/insert
con mapa concurrente y barrera produce dos efectos aunque quede una entrada. No prueba SQL:
la garantía PostgreSQL la verifica el test HTTP/JDBC. No se expone variante defectuosa por API.
Las fixtures se limpian por cliente UUID y sus ventas; nunca se borran datos dev.

## Java/framework y equivalencias

Java aporta MessageDigest, TreeMap, records, UUID y excepciones. JTA aporta la transacción
común; PostgreSQL aporta el claim atómico; JsonMapper serializa la respuesta. Una ConcurrentHashMap
no sustituye un constraint entre procesos. Ni un exists antes del insert ni un cache lock local
protegen el efecto persistente. La operación debe reclamar ANTES de descontar/pagar.

| Aspecto | Quarkus | Laravel | NestJS |
|---|---|---|---|
| Transacción común | REQUIRED/CDI | DB::transaction | transaction del ORM/driver |
| Claim PostgreSQL | SQL ON CONFLICT | insertOrIgnore/SQL, comprobar efecto real | insert onConflict, comprobar affected |
| Hash canónico | MessageDigest SHA-256 | hash('sha256', canonical) | crypto.createHash |
| Replay | JSON persistido | respuesta guardada en DB | respuesta guardada en DB |

Pago aquí significa una fila local en la MISMA DB/transacción. Una API externa no se revierte
con rollback JTA local: requiere idempotencia del proveedor, conciliación y/o outbox/saga según
el contrato. No se implementa integración externa ni se promete exactly-once universal.

## Comandos, SQL y debugger

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab04-smoke.sh
```

La script curl genera un producto sintético e importa snapshot, hace checkout/replay exacto,
prueba payload distinto409 y comprueba stock8. Conserva la evidencia dev.
Ejemplo manual tras importar el producto (sustituir UUID):

```bash
curl -i -H 'Content-Type: application/json' -H 'X-Client-Id: client-1' -H 'Idempotency-Key: sale-1' -d '{"lines":[{"productId":"UUID","quantity":2}]}' http://localhost:8082/api/lab04/sales
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT client_id,operation,idem_key,request_hash,sale_id,response IS NOT NULL AS has_response,expires_at FROM lab04_claims; SELECT sale_id,amount,currency,status FROM lab04_payments'
```

Debugger propuesto, no ejecutado: localhost:5005, CheckoutResource.checkout ->
CheckoutService.checkout; inspeccionar claimed y hash. Ejecutar la misma petición dos veces:
segunda entra rama claimed==0. En rollback exterior observar que flush no confirma la fila.
No registrar claves/respuestas de clientes reales; estos datos son fixtures ficticias locales.

## Esperados y observados

Esperado100 solicitudes: una venta, un pago, un body único, stock9. Payload distinto409,
rollback revierte todas las tablas y libera claim; replay conserva IDs y cantidades; TTL vencida409.
Primera ejecución `./mvnw -B test`: PASS,28 tests,0 fallos/errores/omitidos; incluye100 HTTP.
Verificación final `./mvnw -B verify`: PASS,29 tests,0 fallos/errores/omitidos, incluido
namespace por cliente; empaquetado correcto. Smoke dev8082 PASS: replay exacto, conflicto409,
stock8, un claim completo y un pago21.00 CAPTURED. Proceso propio detenido.
Logs /tmp/banking-lab04-test.log y /tmp/banking-lab04-verify.log. Failsafe mantiene skipITs=true;
las integraciones HTTP/PostgreSQL se ejecutaron con Surefire.

## Alternativas, glosario y límites

Un unique sin replay devolvería error al reintentar, sin recuperar la respuesta perdida.
Un lock Redis exigiría política de expiración y persistencia separada; no es necesario para
este efecto SQL local. El claim puede esperar hasta el timeout transaccional10s bajo contención;
fallos operativos no se convierten en pagos exitosos. No se ha probado un proveedor real.
Glosario: claim=adquirir derecho a ejecutar; replay=respuesta persistida; canonical=representación
estable; TTL=ventana de repetición; namespace=ámbito de una clave.

## Preguntas y respuestas

1. ¿Por qué cliente+operación+clave? Dos clientes pueden usar la misma cadena sin colisionar.
2. ¿Por qué no hash del JSON bruto? El orden y representación de líneas pueden variar sin cambiar el efecto.
3. ¿Qué gana ON CONFLICT? Reclamo atómico entre transacciones y procesos.
4. ¿Qué pasa si el ganador revierte? No queda claim confirmado y otro intento puede reclamar.
5. ¿Por qué guardar body? Recupera exactamente IDs y resultado aun si se perdió la respuesta.
6. ¿Por qué no borrar al vencer? Podría autorizar una segunda venta para una clave ya consumida.
7. ¿Qué ocurre con payload distinto?409 sin ejecutar otro efecto.
8. ¿Un pago externo revierte aquí? No; la demostración es un pago simulado en la misma DB.
9. ¿El test de mapa demuestra el claim SQL? No; contrasta la carrera, la garantía se prueba en PostgreSQL.
10. ¿Cancelar cambia el replay? No; devuelve el resultado original, GET muestra estado actual.

## Ejercicio sin solución

Diseña una política de archivado que permita conservar evidencia de claves vencidas sin
reutilizarlas accidentalmente. Explica qué información mínima necesita reconocer un reintento
antiguo y cómo probarías una carrera entre archivado y checkout.
