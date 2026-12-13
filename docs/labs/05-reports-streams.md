# LAB 05 — Reportes comerciales

## Problema y contrato

Procesar fixtures sintéticas reproducibles de 1k/10k/100k ventas y obtener los mismos
resultados con bucles, Streams y SQL PostgreSQL. Dependencia01 PASS; no se usan ventas
mutables lab03/04. Skills java-runtime-lab, banking-verification y learning-guide.

GET `/api/lab05/reports?size=1000&strategy=FOR` devuelve ReportRun:
strategy, size, elapsedNanos y result. Estrategias FOR/STREAM/SQL; tamaños0/1000/10000/100000;
400 para otros. Resultado: rawSales, uniqueSales, duplicates, total, average, clients,
categories, dates, top10, details, expensive, cheap, hasFood y firstOffice.
PEN con escala2; promedio HALF_UP a2; deduplicación por ID conservando primera aparición.
Top10 por importe descendente y cliente ascendente para empates; no depende de orden HashMap.

Fixture: base2026-01-01, fecha index%30, cliente index%100, dos detalles por venta.
Detalle1 categoría index%3, precio(index%1000+100)/100 y cantidad index%3+1;
detalle2 categoría siguiente, precio2.50 y cantidad2. Cada fila99 de100 repite la98 completa.
Así hay1% duplicados y el mismo conjunto puede generarse en SQL sin insertar300k filas.
Vacío devuelve totales0.00, mapas/listas vacías, firstOffice=null. No hay migración ni escrituras.
No se evalúan filtros de catálogo ni modificaciones de negocio de otros labs.

## Lectura de30/60/120 minutos

- 30: ReportSale/ReportFixture, endpoint y smoke con1k.
- 60: Reports.imperative/streams y ReportService.SQL; comparar mapas y top.
- 120: tests de empates/laziness/complejidad,100k y discusión de mediciones.

```mermaid
flowchart LR
    R[ReportResource] --> S[ReportService]
    S --> F[ReportFixture Java]
    F --> I[Reports.imperative]
    F --> STREAM[Reports.streams]
    S --> SQL[CTE generate_series y agregaciones PostgreSQL]
    I --> DTO[ReportResult equivalente]
    STREAM --> DTO
    SQL --> DTO
```

## Archivos y métodos reales

Bajo `src/main/java/com/banking/lab05/`:

- ReportSale y Detail son records de dominio puro; Detail.total y ReportSale.total usan BigDecimal.
  equals/hashCode de records son por componentes, incluido el contenido de listas.
- Category enum, ReportFixture.generate construye lista inmutable con límite100k.
- ReportResult/ClientTotal, ReportStrategy y ReportRun son contratos inmutables.
- Reports.imperative: LinkedHashMap.putIfAbsent conserva primer ID, HashMap.merge agrega cliente,
  EnumMap.merge agrega categoría, TreeMap agrega fecha. PriorityQueue acotada a10 descarta
  el peor candidato; se ordena el resultado final explícitamente.
- Reports.streams: toMap con merge conserva primera venta y LinkedHashMap como supplier;
  groupingBy/reducing agrega; flatMap desanida detalles; map/reduce suma; partitioningBy
  separa total>=20; sorted/limit calcula top; anyMatch comprueba FOOD; filter/findFirst busca OFFICE.
- Reports.nestedIds: computeIfAbsent construye colecciones por cliente; no comparte listas
  mutables entre grupos. Se usa como ejemplo/test, no se publica otra API innecesaria.
- Reports.duplicateCost: lista con búsqueda lineal vs HashSet; devuelve comparaciones y
  lookups contados, no un tiempo inventado. Límite2000 para evitar ejecutar100k² comparaciones.
- ReportService.report valida límites, mide el recorrido completo y selecciona estrategia.
  SQL usa CTEs raw/unique_sales/sales/detail_rows/clients/categories/days/top;
  DISTINCT deduplica, GROUP BY agrega y ORDER BY resuelve empates. JsonMapper3 convierte
  el JSON SQL a ReportResult, incluidos mapas por enum/LocalDate. Query timeout10s.
- ReportResource.report expone GET bloqueante normal de Quarkus REST, no event loop reactivo.

Tests: ReportsTest compara for/stream y suma parallel sin efectos laterales, vacío, empates,
records, coste y stream lazy/single-use. ReportIntegrationTest compara TODOS los componentes
FOR/STREAM/SQL en cada tamaño contra PostgreSQL real y prueba HTTP/límites.

## Collections, generics y complejidad

Map<K,V> separa tipos de clave y valor; Set<Long> elimina IDs repetidos por equals/hashCode.
List conserva orden/duplicados. HashMap/HashSet tienen acceso promedioO(1), no orden contractual
ni garantíaO(1) para toda distribución de hashes. EnumMap aprovecha el conjunto finito del enum.
merge combina un valor existente; computeIfAbsent crea el grupo una vez; putIfAbsent conserva
primera aparición. Las lambdas de merge/supplier tienen funciones distintas.

Buscar cada ID recorriendo todos los vistos cuestaO(n²) en el peor caso. Un Set reduce el
recorrido aO(n) promedio con memoriaO(n). El contador muestra la diferencia de trabajo sin
atribuirla a un benchmark. PriorityQueue top10 cuestaO(clientes*log10); ordenar todos los
clientes cuestaO(clientes*log clientes). El tamaño de este fixture limita clientes a99 distintos,
por lo que no se afirma un speedup de la cola sobre sorted en este caso pequeño.

## Streams y otras plataformas

Stream es una tubería lazy; operaciones intermedias no recorren datos hasta una terminal.
map transforma uno-a-uno; flatMap aplana uno-a-muchos; filter selecciona; reduce combina;
collect construye un resultado; groupingBy agrupa; partitioningBy siempre separa booleanos.
findFirst/anyMatch pueden cortar el recorrido; sorted necesita ordenación; limit acota salida.
Un Stream se consume una vez, no se reutiliza. El test cuenta invocaciones del mapper antes
y después de toList y comprueba IllegalStateException al reutilizarlo.

No agregar a ArrayList compartida desde parallelStream ni mutar acumuladores sin un collector
correcto. La prueba parallel usa reduce asociativo sin estado compartido. En dinero, el redondeo
se aplica al promedio final; redondear cada suma alteraría asociatividad. El common pool solo
se usa en esa prueba CPU, no para JDBC/I/O bloqueante. Medir antes de paralelizar.

| Plataforma | Relación y diferencia |
|---|---|
| Java InputStream | Bytes/I/O; no es Stream<T> de colecciones y exige cerrar recursos |
| Laravel/PHP Collections | map/filter/groupBy similares; Collections usuales son eager, LazyCollection difiere |
| Node/NestJS Array | map/filter/reduce usualmente eager; Streams de Node manejan I/O y backpressure |
| Go | bucles/slices/maps explícitos; goroutines/channels no son una tubería Stream de Java |
| Kafka Streams | procesamiento de eventos continuo con estado/particiones; no es esta agregación de lista |
| SQL | Ejecuta agregación cerca de datos; puede reducir transferencia, exige plan y medir costo DB |

Java aporta Collections/Stream/generics/records. Quarkus aporta REST, CDI y el EntityManager
para el SQL real. La agregación pura se prueba con JUnit sin iniciar Quarkus.

## Comandos y debugger

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev -Dquarkus.http.port=8082
BASE_URL=http://localhost:8082 bash scripts/lab05-smoke.sh
curl --fail -sS 'http://localhost:8082/api/lab05/reports?size=100000&strategy=SQL'
docker compose exec -T postgres psql -U banking -d banking -c 'EXPLAIN ANALYZE SELECT count(DISTINCT CASE WHEN n%100=99 THEN n-1 ELSE n END) FROM generate_series(0,99999) n'
```

SQL completo en ReportService.SQL; no tablas de fixture que limpiar. El script compara
result normalizado con jq y muestra elapsedNanos de las12 ejecuciones; no compara solo totales.
Debugger propuesto, no ejecutado: localhost5005, ReportResource.report -> ReportService.report
-> Reports.imperative. Inspeccionar unique.size, clientes y PriorityQueue antes del sort.
En streams detenerse antes de collect y observar que aún no se ha materializado el resultado.

## Esperados y observados

Esperado:1k->990 únicas,10 duplicadas,1980 detalles;10k->9900 únicas;100k->99000 únicas.
Mapas, totales, promedio, particiones, top y primera OFFICE iguales en las tres estrategias.
Vacío y empates cubiertos; demo cuadrática1000 supera400k comparaciones vs1000 lookups hash.
Observados2026-12-13: ./mvnw -B test PASS35 tests; ./mvnw -B verify PASS35 tests,
0 fallos/errores/omitidos y jar generado. Integración PostgreSQL y HTTP en Surefire;
Failsafe conserva skipITs=true. Equivalencia completa de los4 tamaños PASS.
Contador real:495000 comparaciones vs1000 lookups,990 IDs únicos.
Primera muestra100k: FOR443.91ms, STREAM380.55ms, SQL652.72ms; incluye generación y recorrido,
sin calentamiento ni control de carga, no establece ranking general.
EXPLAIN ANALYZE de deduplicación100k: Aggregate/Sort/FunctionScan, external merge1768kB,
Execution Time74.377ms y Planning0.223ms. Este query es solo deduplicación, no todo el reporte.
Logs /tmp/banking-lab05-test.log y /tmp/banking-lab05-verify.log.

Smoke dev8082: `BASE_URL=http://localhost:8082 bash scripts/lab05-smoke.sh` PASS,
12 reportes completos iguales por tamaño. Total1k16810.86,10k168102.66,100k1681020.66 PEN.
Otra muestra100k: FOR602.99ms, STREAM809.95ms, SQL804.58ms: el orden relativo cambió
respecto al test, reforzando que no es un benchmark. Proceso dev propio detenido.

## Alternativas y límites

Usar ventas reales requeriría paginación/snapshot y controlar cambios concurrentes; se elige
fixture reproducible para aislar Java y SQL. CTE evita nuevas tablas mutables sin sustituir
la prueba de motor SQL. elapsedNanos incluye generación Java o generación/agregación SQL y
transferencia: no separa CPU, red ni calentamiento. No es JMH ni se promete speedup.
Top y agrupaciones se devuelven agregados; no se envían100k ventas por HTTP.

## Glosario y preguntas

Collector: acumulación de terminal; lazy: evalúa al consumir; stable tie-break: regla explícita
para empates; boxing: convertir primitivo a objeto; pipeline: operaciones encadenadas.

1. ¿Por qué HashMap no ordena top? Su iteración no define ranking; se aplica Comparator.
2. ¿Por qué BigDecimal.compareTo para umbral? Compara valor numérico sin depender de escala equals.
3. ¿Por qué deduplicar antes de sumar? Evita cobrar/recontar el mismo ID dos veces.
4. ¿Qué hace flatMap? Convierte listas de detalles en un recorrido plano.
5. ¿Puede reutilizarse un Stream? No; crear uno nuevo desde la fuente.
6. ¿Por qué no parallelStream sobre EntityManager? No es thread-safe ni transporta su transacción a workers.
7. ¿Set siempreO(1)? Es promedio con hashes adecuados; no una garantía universal.
8. ¿Por qué top desempata por cliente? Hace reproducible la salida cuando coinciden importes.
9. ¿SQL será siempre más rápido? No; depende de cardinalidad, plan, red y carga.
10. ¿La demo cuenta benchmarks? Cuenta operaciones; los tiempos observados tienen límites explícitos.

## Ejercicio sin solución

Añade filtro de fecha inclusivo a las tres implementaciones y conserva equivalencia para un
intervalo vacío, una fecha y todo el fixture. Explica en qué fase debes aplicar deduplicación
y qué ocurre si dos representaciones del mismo ID discrepan en fecha.
