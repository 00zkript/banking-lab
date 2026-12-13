# LAB 03 — Ventas transaccionales

## Problema y contrato

Una venta multilínea debe conservar stock, precio histórico, total y movimientos juntos.
Un error tras el primer descuento no puede dejar stock perdido ni ventas parciales.
Dependencia 02 PASS; skills quarkus-persistence, banking-architecture, banking-verification,
learning-guide. El catálogo se reutiliza solo para importar un snapshot una vez:
no se actualizan tablas previas ni se comparten tablas mutables con otros labs.

| Método/ruta | Contrato |
|---|---|
| POST /api/lab03/products/{catalogId}/import | Copia id, SKU, precio y stock a lab03_products; 201 o409 si ya existe |
| GET /api/lab03/products/{id} | Snapshot y stock actual aislado; 200/404 |
| POST /api/lab03/sales | SaleRequest con líneas; 201 con Location/SaleView |
| GET /api/lab03/sales/{id} | Precio histórico y total de la venta; 200/404 |
| POST /api/lab03/sales/{id}/cancel | Compensa una sola vez; repetición devuelve CANCELLED sin compensar otra vez |

```json
{"lines":[{"productId":"UUID-real-importado","quantity":1},{"productId":"UUID-real-importado","quantity":2}]}
```

Líneas 1..100, quantity 1..10000, UUID obligatorio. Se consolidan IDs repetidos ANTES de
bloquear. Totales BigDecimal PEN, timestamps Instant UTC con micros. Total=sum(unitPrice*quantity).
Stock nunca negativo; cada línea consolidada tiene un movimiento SALE negativo y, tras
cancelación, uno CANCELLATION positivo. UNIQUE(sale,product,kind) defiende la compensación.
Sin pagos, clientes o idempotencia de creación en este spec; repetir POST crea otra venta.

## Lectura de 30/60/120 minutos

- 30: contrato, SaleRequest/SaleView, SaleResource y scripts/lab03-smoke.sh.
- 60: SaleService.execute/cancel, SaleStore y V3__lab03_sales.sql; tests de rollback.
- 120: TransactionProbe, deadlock JDBC, anomalía Read Committed y preguntas.

```mermaid
flowchart LR
    C[Catálogo lab01] -->|snapshot sin modificar origen| P[(lab03_products)]
    R[SaleResource] --> S[SaleService CDI REQUIRED]
    S --> O[Consolidar TreeMap y ordenar locks UUID]
    O --> P
    S --> DB[(lab03_sales / sale_lines / movements)]
```

## Archivos, métodos y recorrido

`src/main/java/com/banking/lab03/`:

- StockProduct, Sale, SaleStatus, SaleLine, StockMovement: entidades de tablas lab03.
  SaleStatus es enum; líneas guardan precio y subtotal propios, no calculan desde producto actual.
- SaleRequest, SaleView, StockView: records del contrato; no serializar entidades JPA.
- SaleStore: repositorio Panache de Sale, consultas de líneas y EntityManager para sus entidades.
  product/sale reciben opción de PESSIMISTIC_WRITE; importSnapshot usa INSERT ON CONFLICT
  para no resetear stock bajo importaciones concurrentes.
- SaleService.importProduct: consulta el DTO del catálogo y copia una vez. No mantiene FK
  hacia lab01; es una instantánea educativa explícita, no sincronización entre catálogos.
- SaleService.create -> execute: @Transactional REQUIRED, TreeMap.merge consolida cantidades,
  adquiere locks en orden UUID, comprueba stock, guarda venta/líneas/movimientos y flush.
  Hibernate dirty checking persiste stock y total. Ningún save separado confirma una línea.
- SaleService.cancel: bloquea primero la venta; si CANCELLED, solo consulta. Si COMPLETED,
  bloquea productos en el mismo orden, devuelve stock y agrega movimientos compensatorios;
  nunca borra historial. Conserva total histórico.
- SaleService.experiment: acceso CDI solo dev/test, sin endpoint; falla después de flush del
  primer débito o tras flush final. En producción rechaza antes de escribir.
- SaleResource: endpoints HTTP normales, sin toggles de fallos ni demos defectuosas.
- V3__lab03_sales.sql: tablas aisladas, FKs, importes NUMERIC(22,2) para total agregado,
  checks de stock/signos/subtotal y unicidad de producto por venta/movimientos.

`src/test/java/com/banking/lab03/SaleTest.java` recorre HTTP, consolidación, histórico,
rollback en dos puntos, validación, cancelación concurrente, deadlock y aislamiento.
TransactionProbe existe exclusivamente en src/test: muestra checked por defecto,
rollbackOn para checked y REQUIRES_NEW incorrectamente separado del caso de uso.
Las fixtures se crean con SKU aleatorio, se importan y se limpian por UUID en banking_test.

## Límites transaccionales y Java vs framework

Java aporta TreeMap, merge, BigDecimal, UUID, records y orden de locks. Quarkus aporta CDI,
validación y JTA; Hibernate aporta dirty checking y traducción a SQL; PostgreSQL aporta
MVCC, bloqueos, constraints y rollback. @Transactional solo actúa al pasar por el bean CDI.
El método privado execute corre dentro del método público create/experiment ya interceptado.

REQUIRED se une a la transacción del llamador o crea una. REQUIRES_NEW suspende la anterior,
crea y confirma otra; por eso un débito interno independiente no se revierte al fallar la venta
externa. Es un defecto demostrado SOLO en TransactionProbe, no en el flujo HTTP normal.
Una RuntimeException provoca rollback; checked por defecto no. rollbackOn=CheckedFailure.class
cambia ese comportamiento. Los fallos normales usan ApiException, que es RuntimeException.

Flush envía SQL pero no confirma. El test fuerza flush antes de fallar y comprueba stock,
venta, líneas y movimientos intactos. Precio histórico sigue igual aunque el test actualice
la cotización del snapshot. La transacción tiene timeout10s; no se comparte EntityManager
ni entidad gestionada con threads de otro caso de uso.

## Deadlock real y aislamiento

La prueba toma fila A desde una conexión y B desde otra; una barrera garantiza que ambas
retienen su primer lock. Después solicitan la fila contraria. PostgreSQL debe detectar
40P01 y abortar una; la otra confirma. statement_timeout6s, lock_timeout4s y Future12s
acotan la prueba; no hay sleeps ni dependencia probabilística para formar el ciclo.
Tras ello dos ventas con orden de entrada opuesto pasan por el servicio, que ordena UUID,
y confirman sin deadlock; stock final8 en ambos productos del caso.

La prueba Read Committed usa dos conexiones JDBC: un cambio no confirmado no es visible
(sin dirty read); tras commit ajeno una segunda SELECT de la misma transacción ve el valor
nuevo (non-repeatable read). PostgreSQL trata Read Uncommitted como Read Committed.
Read Committed también permite phantoms; Repeatable Read usa snapshot estable pero puede
permitir write skew; Serializable puede abortar y requiere retry. No se atribuyen todas las
anomalías a todos los niveles; las demostradas aquí son no lectura sucia, lectura no repetible
y deadlock. Bloquear filas conocidas no implementa por sí solo invariantes arbitrarios entre rangos.

## Laravel y NestJS

| Objetivo | Quarkus | Laravel | NestJS |
|---|---|---|---|
| Atomicidad venta | @Transactional REQUIRED | DB::transaction | transacción del ORM |
| Bloquear producto/venta | PESSIMISTIC_WRITE | lockForUpdate dentro de transacción | pessimistic_write/SQL FOR UPDATE |
| Histórico | entidad SaleLine propia | modelo detalle con precio guardado | entidad detalle/DTO |
| Compensación | movimiento CANCELLATION | movimiento compensatorio | mismo patrón, no delete |
| Nueva transacción | REQUIRES_NEW | conexión/transacción independiente explícita | transacción independiente explícita |

Callbacks async, jobs o una promesa en NestJS no heredan automáticamente una transacción.
Un lock de caché Laravel no confirma varias escrituras SQL juntas. El orden global de locks
es necesario en cualquier lenguaje; compartir el mismo servidor no previene deadlocks.

## Comandos y observación

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab03-smoke.sh
```

La script curl contiene payloads completos, genera catálogo sintético, importa, vende con
líneas duplicadas y cancela dos veces. Conserva evidencia dev; no borra datos propios.
Las UUID de estos ejemplos deben sustituirse por los IDs de respuestas reales:

```bash
curl -i -X POST http://localhost:8082/api/lab03/products/UUID-CATALOGO/import
curl -i -H 'Content-Type: application/json' -d '{"lines":[{"productId":"UUID-IMPORTADO","quantity":2}]}' http://localhost:8082/api/lab03/sales
curl -i -X POST http://localhost:8082/api/lab03/sales/UUID-VENTA/cancel
docker compose exec -T postgres psql -U banking -d banking -c 'SELECT id,status,total FROM lab03_sales; SELECT sale_id,product_id,quantity,unit_price,line_total FROM lab03_sale_lines; SELECT sale_id,product_id,kind,delta FROM lab03_movements'
```

Debugger propuesto, no ejecutado: arrancar dev sin -Ddebug=false, adjuntar localhost:5005;
breakpoints SaleResource.create -> SaleService.execute -> SaleStore.product con lock.
Inspeccionar quantities tras merge, producto stock antes/después, sale.total y flush.
SQL logging temporal -Dquarkus.hibernate-orm.log.sql=true. En test de rollback observar SQL
antes del RuntimeException; no confundir esos INSERT/UPDATE con commit.

## Esperados y observados

Esperados: venta de 3 unidades a10.50 y2 a5.00 da41.50; 2 líneas consolidadas; stock7/8;
catálogo permanece10/10; rollback conserva stock y recuentos; cancelación concurrente
solo un movimiento compensatorio por producto; deadlock40P01 y posterior recuperación.
Observado: ./mvnw -B verify PASS, 22 tests, 0 fallos/errores/omitidos; jar generado.
Los 7 tests nuevos verifican todos los casos anteriores, incluido 40P01/COMMIT y dos ventas
posteriores sin deadlock. Primera ejecución test: 2 fallos por lecturas obsoletas del contexto
JPA extendido del test; se delimitaron también product/get con @Transactional, evitando
reutilizar entidades fuera de la transacción que leyó el estado. No se eliminaron assertions.
Logs: /tmp/banking-lab03-test.log y /tmp/banking-lab03-verify.log.
Failsafe sigue skipITs=true; los tests HTTP/JDBC se ejecutaron en Surefire con PostgreSQL real.

## Alternativas, glosario y límites

Una UPDATE condicional es suficiente para una reserva de una fila, pero no sustituye la
transacción común de venta/líneas/movimientos. Optimismo con retry es alternativa, a costa
de repetir el caso de uso completo. Se elige bloqueo ordenado para enseñar el límite real.
No hay efectos externos; la atomicidad demostrada es local en PostgreSQL. No hay idempotencia
para crear ventas todavía. StockProduct es snapshot aislado, no nueva infraestructura.
Glosario: compensar = agregar efecto inverso auditable; deadlock = ciclo de espera;
MVCC = versiones de filas; snapshot = vista temporal; REQUIRED = transacción común.

## Preguntas y respuestas

1. ¿Por qué consolidar antes de bloquear? Evita descontar dos veces sin considerar la suma.
2. ¿Por qué ordenar UUID? Todos los escritores adquieren los locks en el mismo orden.
3. ¿Flush equivale a commit? No; el test falla tras flush y demuestra rollback total.
4. ¿Por qué guardar precio? El catálogo puede cambiar después de vender.
5. ¿Por qué bloquear la venta al cancelar? Dos cancelaciones deben decidir sobre estado serializado.
6. ¿Qué hace UNIQUE de movimientos? Defiende compensación única por venta/producto/tipo.
7. ¿REQUIRES_NEW ayuda siempre? No; puede confirmar un débito que el rollback exterior no deshace.
8. ¿Checked revierte por defecto? No; el test contrasta rollbackOn explícito.
9. ¿Un deadlock corrompe stock? PostgreSQL aborta una transacción; el llamador debe manejar/reintentar.
10. ¿Read Committed es snapshot de toda la transacción? No; cada sentencia puede ver commits nuevos.

## Ejercicio sin solución

En una copia aislada, reemplaza el orden UUID de una sola operación por orden de entrada.
Diseña un test con dos productos y una barrera que muestre el riesgo. Explica por qué
capturar y ocultar 40P01 podría producir una respuesta engañosa.

Smoke dev: `BASE_URL=http://localhost:8082 bash scripts/lab03-smoke.sh` PASS;
venta 02795624-2da5-4a6d-bf89-50973339ccef, producto 644e5757-8551-4332-ae92-eb946689a161.
Una línea consolidada cantidad3, unitario10.50, total31.50, stock7 tras venta y10 tras cancelar
2 veces; catálogo siempre10. Proceso propio dev detenido tras verificación.
