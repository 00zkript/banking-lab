# LAB 01 — Catálogo empresarial

## Problema y contratos

Crear y consultar productos sin exponer entidades JPA. Dependencia: bootstrap verificado.
Skills: quarkus-persistence, banking-architecture, banking-verification y learning-guide.
Las escrituras de ProductService entran mediante CDI y tienen @Transactional; cada petición
confirma o revierte todos sus cambios. No hay Kafka ni integración con otros labs.

| Operación | Endpoint | Resultado |
|---|---|---|
| Crear | POST /api/lab01/products | 201, Location y ProductView |
| Buscar | GET /api/lab01/products/{id} | 200 o 404 |
| Actualizar parcialmente | PATCH /api/lab01/products/{id} | 200, 400, 404 o 409 |
| Listar | GET /api/lab01/products | ProductPage: items,total,page,size |
| Desactivar | POST /api/lab01/products/{id}/deactivate | 200; INACTIVE, sin borrar historial |

SKU case-sensitive normalizado por contrato a `[A-Z0-9][A-Z0-9_-]{0,63}`; la base impone
unicidad incluso bajo carrera. Nombre no vacío, máximo 160; descripción máximo 2000.
Precio no negativo PEN, hasta 12 enteros y 2 decimales: precisión adicional se rechaza,
no se redondea. Stock entero >=0. UUID y timestamps UTC generados en servicio.
PATCH usa null/ausencia como campo omitido: descripción se puede vaciar con `""`.
Estado ACTIVE/INACTIVE; la desactivación repetida sigue siendo INACTIVE.
Paginación base cero, page 0..100000, size 1..100; orden estable createdAt,id.
Filtros name (subcadena literal case-insensitive), status, minPrice/maxPrice inclusivos.
Los parámetros se enlazan, no se concatenan valores del usuario al HQL.

```mermaid
flowchart LR
    R[ProductResource] --> S[ProductService CDI: transacción]
    S --> P[ProductRepository Panache]
    P --> D[(lab01_products: PostgreSQL)]
    S --> M[ProductMapper: ProductView]
    E[ApiExceptionMapper / ValidationExceptionMapper] --> H[HTTP 400 / 404 / 409]
```

## Lectura de 30/60/120 minutos

- 30: contrato anterior, DTOs, ProductResource y scripts/lab01-smoke.sh.
- 60: ProductService, ProductRepository, V1__lab01_products.sql y tests HTTP.
- 120: carrera de SKU, rollback, inspección SQL y debugger; responder preguntas y replicar.

## Recorrido de archivos y métodos

Bajo `src/main/java/com/banking/lab01/`:

1. `dto/CreateProduct.java` y `PatchProduct.java`: records con Bean Validation.
   Create exige campos obligatorios; Patch valida solo los valores presentes.
2. `entity/Product.java` y `ProductStatus.java`: entidad y enum persistido como texto.
   No se devuelve la entidad por HTTP. Las columnas usan el contrato Flyway.
3. `repository/ProductRepository.java`: `PanacheRepositoryBase<Product, UUID>`.
4. `service/ProductService.java`: create construye entidad y llama persist; require usa
   findByIdOptional/orElseThrow para ausencia; patch cambia la entidad gestionada;
   deactivate cambia estado; list construye filtros y usa count y find().page().list().
   flushUniqueSku fuerza SQL para detectar el constraint específico y transforma la
   excepción en ApiException 409; el RuntimeException provoca rollback de la transacción.
5. `dto/ProductMapper.java`: toView convierte entidad a record; ProductPage contiene DTOs.
6. `resource/ProductResource.java`: recibe/valida JSON, delega y construye Location en creación.
7. `shared/ApiException*`, `ApiError` y `ValidationExceptionMapper`: formato de errores de
   aplicación y validación reutilizable, sin dependencias hacia labs. No exponen SQL ni stack.
8. `src/main/resources/db/migration/V1__lab01_products.sql`: tabla aislada con unique/checks.
9. `src/test/java/com/banking/lab01/ProductTest.java`: ciclo HTTP completo, entradas inválidas,
   servicio CDI, carrera con latch y rollback de SKU+stock. Limpia solo SKUs propios aleatorios.

`persist` registra una entidad nueva; no equivale a commit. Hibernate observa cambios en una
entidad gestionada (dirty checking) y los escribe al flush, sin un save explícito en patch.
`flush` envía SQL dentro de la transacción; commit confirma y libera locks; rollback deshace
incluso cambios ya enviados por flush. Un chequeo previo count no impediría duplicados
concurrentes: la restricción única PostgreSQL decide quién confirma.
`find` construye una consulta Panache; `list` la ejecuta; `count` devuelve cantidad sin cargar
entidades; Optional representa ausencia y evita usar null como respuesta de búsqueda.
El count y la página son dos consultas: no se promete snapshot estable entre peticiones concurrentes.

Repository separa consultas de la entidad. Active Record (`PanacheEntity`) pondría operaciones
sobre la entidad misma; aquí se elige Repository para mostrar inyección y responsabilidades,
sin agregar interfaces o puertos que el CRUD no necesita. No hay bloqueos de inventario aún.

## Java vs framework y equivalencias

Java aporta records, UUID, BigDecimal, Instant, Optional, try-with-resources y bucles.
Jakarta REST define rutas; CDI crea/intercepta servicios; Jakarta Validation valida entradas;
JTA delimita transacciones; Hibernate/Panache convierte operaciones a SQL; Flyway versiona DDL.
No crear ProductService con new: perdería interceptores de validación y transacción.

| Objetivo | Quarkus | Laravel | NestJS |
|---|---|---|---|
| Validación entrada | records + Bean Validation | FormRequest | DTO + ValidationPipe |
| Servicio inyectado | CDI constructor | container | provider constructor |
| Transacción | @Transactional | DB::transaction | transaction del ORM |
| Persistencia | Panache Repository | Eloquent/query builder | Repository del ORM |
| Serialización | ProductMapper/ProductView | API Resource | mapper/response DTO |
| Unicidad concurrente | UNIQUE PostgreSQL + 409 | unique DB + manejo QueryException | unique DB + manejo driver |

## Comandos reproducibles y payloads

```bash
bash scripts/up.sh
./mvnw -B test
./mvnw -B verify
./mvnw quarkus:dev
# Otra terminal, requiere curl y jq:
bash scripts/lab01-smoke.sh
```

Ejemplo de creación completo (usar otro SKU si ya existe):

```bash
curl -i -H 'Content-Type: application/json' -d '{"sku":"LAPTOP-001","name":"Laptop","description":"Equipo educativo","price":"1500.50","stock":10}' http://localhost:8080/api/lab01/products
curl -i 'http://localhost:8080/api/lab01/products?name=lap&status=ACTIVE&minPrice=100&maxPrice=2000&page=0&size=10'
# Reemplazar UUID por el id real obtenido:
curl -i -X PATCH -H 'Content-Type: application/json' -d '{"price":"1600.00","stock":9}' http://localhost:8080/api/lab01/products/UUID
curl -i -X POST http://localhost:8080/api/lab01/products/UUID/deactivate
```

Negativo: repetir SKU ->409; precio `"1.001"`/stock -1 ->400; UUID inexistente ->404.
La script genera SKU único y conserva su fixture sintético inactivo en dev.
Los tests usan banking_test, nunca eliminan productos dev.

```bash
docker compose exec -T postgres psql -U banking -d banking -c "SELECT id,sku,price,stock,status,created_at,updated_at FROM lab01_products ORDER BY created_at DESC LIMIT 5"
docker compose exec -T postgres psql -U banking -d banking_test -c "SELECT installed_rank,version,description,success FROM flyway_schema_history ORDER BY installed_rank"
```

Debugger propuesto (no ejecutado): `./mvnw quarkus:dev`, adjuntar localhost:5005;
breakpoints ProductResource.create -> ProductService.create -> flushUniqueSku.
Inspeccionar id, scale de price, entidad gestionada y SQL con logging dev temporal
`-Dquarkus.hibernate-orm.log.sql=true`; detener en patch y observar que no llama persist.

## Verificación

Esperados: 8 tests
(3 bootstrap +5 catálogo) sin fallos; carrera 201/409 y una fila; PATCH conflictivo conserva
stock anterior; smoke dev crea, consulta, filtra, actualiza y desactiva; Flyway V1 aplicada.

Observados (2026-12-13): `./mvnw -B clean verify` PASS, 8 tests, 0 fallos/errores/omitidos;
compilación Java 21 y empaquetado correctos. Failsafe mantiene la configuración previa
skipITs=true; estas integraciones HTTP/JDBC corrieron con QuarkusTest/Surefire.
El test de carrera recibió exactamente 201 y 409 y verificó una sola fila. El de PATCH
comprobó rollback del stock y SKU. SQL: V1 success=true y 0 productos en banking_test
tras limpiar fixtures. Smoke en 8080 PASS; fixture da651223-69a3-48ac-b218-52d6a7653f01,
precio 101.25, stock 9, INACTIVE confirmados con psql. El primer proceso propio en 8080
no pudo enlazar el puerto ocupado y se detuvo; se pasó a 8082 sin parar el proceso existente.
Una consulta anticipada a 8082 falló por conexión mientras Quarkus aún arrancaba.
Reintento con `BASE_URL=http://localhost:8082 bash scripts/lab01-smoke.sh`: PASS,
fixture 365da08b-f6b2-4836-add7-190a3dc460f7. Proceso propio detenido tras verificar.

Fallos corregidos: fixtures con SKU minúsculo (se cambió a mayúsculas); Consumes global
que exigía JSON en deactivate sin body (se limitó a create/patch); inserción duplicada
en Hibernate 8 envuelta en EntityExistsException (se inspeccionan causas PersistenceException
para el constraint específico); precisión nanosegundos vs microsegundos PostgreSQL
(se generan timestamps truncados a micros). No se relajaron assertions ni constraints.
Logs: /tmp/banking-lab01-test.log, /tmp/banking-lab01-verify.log; reportes en target/surefire-reports.

## Alternativas y límites

No hay borrado físico, API monetaria multimoneda, autenticación ni integración Kafka.
No se usa synchronized para unicidad: solo protegería una JVM. Flyway controla el esquema;
no se edita V1 una vez aplicada. Una validación HTTP aislada sería insuficiente: constraints
protegen SQL y tests de servicio comprueban las interceptaciones CDI. Concurrencia de PATCH
sobre el mismo producto no ofrece control optimista en este spec; no es una reserva de stock.

## Glosario y preguntas

DTO: datos del contrato; entidad: objeto gestionado persistente; flush: sincronización con SQL;
commit: confirmación; dirty checking: detección de cambios; constraint: invariante de DB.

1. ¿Por qué no devolver Product? Acoplaría el contrato al modelo JPA y su sesión.
2. ¿Por qué usar BigDecimal desde cadena? Evita representación binaria de dinero.
3. ¿Un count previo evita SKU repetido? No; dos transacciones pueden ver cero simultáneamente.
4. ¿Qué garantiza el 409 bajo carrera? UNIQUE en PostgreSQL y traducción del constraint concreto.
5. ¿Por qué flush antes de devolver DTO? Hace observable el conflicto dentro del método.
6. ¿Flush confirma? No; el test de PATCH demuestra rollback después del SQL.
7. ¿Por qué no guardar explícitamente patch? La entidad está gestionada en la transacción.
8. ¿Se necesitan puertos hexagonales? No para este CRUD; el límite Repository es suficiente.
9. ¿Cómo se aísla el test? Base banking_test y prefijo SKU aleatorio con limpieza propia.
10. ¿Qué significa Optional aquí? Producto existente o ausencia, traducida a 404.

## Ejercicio sin solución

Añade en una copia un filtro de SKU exacto, manteniendo paginación y parámetros enlazados.
Diseña un test positivo y uno negativo y explica por qué no debes concatenar el SKU al HQL.
