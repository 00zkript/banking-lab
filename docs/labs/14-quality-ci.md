# LAB14 — Calidad, seguridad y GitHub Actions

## Problema y lectura30/60/120 minutos

Dependencia13 PASS. Skills banking-verification, banking-architecture y learning-guide.
Este spec agrega calidad y observación al monolito educativo; no cambia las invariantes
financieras ni implementa servicios cloud. Conserva Java21,Wrapper,BOM Quarkus4.0.2 y Compose.

- 30 minutos: FeePolicy/FeeQuoteService,QualityHttpTest y script lab14-smoke.
- 60 minutos: refactor NotificationProvider,CorrelationFilter,POM JaCoCo y métricas/health.
- 120 minutos: workflow,scanner negativo,guía OWASP,ejemplos Azure e entrevista final.

Una suite verde debe dar evidencia de comportamiento, no solo porcentaje. También debe
ser posible relacionar una respuesta con su log, observar disponibilidad y reproducir
los comandos del pipeline sin afirmar un estado remoto que no se ha ejecutado.

```mermaid
flowchart LR
    HTTP[Solicitud REST] --> CORR[CorrelationFilter UUID/MDC]
    CORR --> RESOURCE[FeeResource parse/validación]
    RESOURCE --> APP[FeeQuoteService]
    APP --> STRATEGY[FeePolicy: PercentageFee o FixedFee]
    APP --> METRICS[Micrometer contador por plan]
    CORR --> LOG[Log JSON sin payload ni credenciales]
    CI[GitHub Actions] --> SCAN[Scanner y fixture negativa/XML]
    SCAN --> COMPOSE[Compose PostgreSQL/Kafka]
    COMPOSE --> VERIFY[Wrapper clean verify]
    VERIFY --> REPORT[Surefire y JaCoCo HTML/XML/CSV]
    REPORT --> CLEAN[always: limpiar runner efímero]
```

## Contratos y código real

GET `/api/lab14/fees?amount=100.50&plan=STANDARD` devuelve200 con plan,amount,fee,total,
currencyPEN y roundingHALF_UP. STANDARD es1% con mínimo0.50 y tope10.00; PREMIUM es fijo0.25.
El ejemplo100.50 producefee1.01,total101.51 o,con PREMIUM,fee0.25,total100.75. Amount positivo,
máximo12 enteros/2 decimales. Precisión extra se rechaza; solo la comisión porcentual se
redondea explícitamente HALF_UP. Plan desconocido,importe ausente/no numérico o inválido400.
La query amount se limita a64 caracteres antes de construir BigDecimal.

La cotización no cobra dinero ni consulta DB; no se agregan migraciones ni una nueva tabla.
Se reutiliza Money del dominio13 como valor estable. Las transferencias13 siguen sin comisión.
FeeResource recibe String para controlar el parsing: la conversión automática JAX-RS de
query a BigDecimal daba404 para texto inválido; el adaptador ahora lo traduce a400 genérico.

Archivos `src/main/java/com/banking/lab14/domain/{FeePolicy,FixedFee,PercentageFee}.java`:
estrategias puras intercambiables bajo `fee(Money)`. El resultado es BigDecimal escala2.
`application/FeeQuoteService` selecciona una estrategia en un mapa inmutable por enum y
devuelve Quote separado de JPA. Las estrategias validan configuración al construirse.

```java
BigDecimal fee = policies.get(selected).fee(money);
metrics.counter("banking.fee.quotes", "plan", selected.name()).increment();
```

El contador solo etiqueta los dos planes conocidos; no usa accountId,eventId,UUID ni texto
arbitrario del cliente como tags. Cuenta cotizaciones exitosas. HTTP metrics permiten
observar respuestas400/413 por separado; el contador de fees no afirma un cobro financiero.

| SOLID/patrón | Ejemplo ejecutable | Razón |
|---|---|---|
| SRP | FeeResource parsea HTTP;FeePolicy calcula;Service coordina | cambios de transporte no alteran redondeo |
| OCP/Strategy | FixedFee/PercentageFee implementan FeePolicy | nueva fórmula no modifica fórmulas existentes |
| LSP | ambos reciben Money y devuelven fee no negativo escala2 | mismo contrato,configuración inválida rechazada |
| ISP | NotificationProvider solo deliver(eventId) | aplicación no conoce armar/gate del simulador |
| DIP/Adapter | ResilientProviderAdapter traduce FT a Unavailable | dispatcher depende del puerto propio |
| Repository | PostgresLedger implementa Ledger con Panache | mantiene entidades/SQL fuera del dominio |

Refactor real en13: antes NotificationDispatcher capturaba una excepción de SmallRye.
Ahora SimulatedProvider conserva las protecciones FT y ResilientProviderAdapter es la única
implementación de NotificationProvider. Su catch de FaultToleranceException crea Unavailable
con causa; la aplicación captura solo esa excepción del puerto. La decisión de retry durable,
locks,transacciones y movimientos no cambia. Las pruebas13 completas verifican la regresión.
No se añade Factory ni Decorator: un nombre de patrón sin una responsabilidad necesaria
introduciría indirection adicional sin mejorar este corte.

## Observabilidad y seguridad HTTP

`shared/CorrelationFilter.java` se aplica a REST. Acepta un solo X-Correlation-Id UUID
canónico,normaliza a minúsculas o genera otro UUID si falta. Un valor inválido/múltiple
produce400 con ApiError; la respuesta conserva un ID generado seguro. Guarda el UUID en
propiedad de solicitud y MDC,lo devuelve en header y limpia MDC en finally después del log.
20 solicitudes concurrentes comprueban que cada respuesta conserva su identidad.

Cada registro `http_request_completed` contiene MDC correlationId,httpMethod,httpStatus;
el formato JSON incluye campos técnicos de logging. No se registran URI/query,body,titular,
Authorization ni Idempotency-Key. El cuerpo con413 puede ser rechazado por la capa HTTP
antes de entrar a REST; no se promete header de este filtro en respuestas previas a REST.
No se afirma tracing distribuido: el envelope Kafka mantiene su correlationId de negocio,
por ejemplo operationId en13. Fuentes de
[logging JSON/MDC de Quarkus](https://quarkus.io/guides/logging/).

`quarkus.http.limits.max-body-size=64K` limita payload antes del caso de uso. Una prueba
envía70KB a apertura de cuenta y exige413. No se introduce una política de cobro ni auth
ficticia sobre endpoints anteriores. Validación,DTOs y errores400/404/409/503 siguen vigentes.

Endpoints operacionales provistos por extensiones:

| Endpoint | Significado |
|---|---|
| /q/health/live | el proceso puede responder; no demuestra que se pueda transferir |
| /q/health/ready | checks automáticos de dependencias registradas,DB y canales Kafka |
| /q/metrics | Prometheus con HTTP/JVM y banking_fee_quotes_total por plan |

Un health UP no prueba saldo correcto,Outbox vacía o todos los consumidores manuales sanos.
La revisión del cierre encontró ticks después de cerrar JPA;los tres schedulers de12/13
ahora usan `skipExecutionIf=Scheduled.ApplicationNotRunning.class`. Evita iniciar trabajo
antes de startup o tras ShutdownEvent,según el
[ciclo de vida del scheduler](https://quarkus.io/guides/scheduler-reference/).
No drena automáticamente un send ya iniciado;la intención durable y el lease permiten
recuperarlo. El cierre operativo se comprueba además de los endpoints;no basta un200 previo.
Las invariantes financieras siguen probándose en SQL y tests. No se crean umbrales de
backlog arbitrarios. Micrometer y Health usan las extensiones del BOM; referencias
[métricas](https://quarkus.io/guides/micrometer/) y
[health](https://quarkus.io/guides/smallrye-health/).

## OWASP, secretos y autorización conceptual

Referencia de riesgos:
[OWASP API Security Top10](https://api-security.owasp.org/editions/2023/en/0x11-t10/).
Esta revisión no equivale a certificación ni a pentest completo.

| Riesgo | Control/evidencia del lab | Límite que permanece |
|---|---|---|
| BOLA/propiedad de objeto | UUID no se trata como identidad ni autorización | falta identidad autenticada y comprobar titular por cuenta en backend |
| Consumo no acotado | body64KiB,historial≤100,pools/timeouts previos,Bulkhead | sin rate-limit global del backend |
| Inyección/mass assignment | DTO separado,JPA/SQL con parámetros,correlation UUID | no se declara sanitización universal de datos libres |
| Exposición de información | ApiError genérico,log sin payload/auth/keys | health/metrics deben restringirse en despliegue real |
| Configuración/experimentos | hooks previos restringen LaunchMode.NORMAL | gates se verifican en smoke de jar; no autentican las rutas financieras |
| Secretos/cadena de suministro | .env.* ignorado,scanner de patrones,acciones por SHA | detector limitado,no historia Git ni inventario de CVEs ejecutado |

X-Client-Id define namespace de idempotencia, no una sesión confiable. Un diseño autorizado
usaría un principal validado,verificaría scopes/roles y pertenencia de cuenta dentro del
backend,con denegación por defecto. Autenticar un JWT en un gateway no resuelve por sí solo
que un usuario sustituya un accountId ajeno. No se afirma protección de autorización que
este laboratorio no implementa. Esa parte del spec es conceptual.

`scripts/lab14-secrets.sh` inspecciona superficies src/scripts/docs/specs/.github/.mvn y
archivos raíz explícitos. Reconoce algunos formatos de tokens y claves privadas; imprime
solo rutas. No inspecciona .aws,archivos privados locales ni todo formato posible de secreto.
Credenciales banking_local del Compose son fixtures ficticias suministradas. `lab14-quality.sh`
crea un token sintético en /tmp,exige exit1 y comprueba que el valor no aparece en la salida;
lo elimina al terminar. También parsea XML APIM. Un secreto real expuesto requeriría revocarlo
y rotarlo, no solo borrarlo del último commit. No se introducen credenciales reales.

## Pruebas y cobertura sin umbral arbitrario

- FeePolicyTest: mínimo,redondeo HALF_UP,tope,inmutabilidad y configuraciones negativas.
- NotificationBoundaryTest: Mockito/BDD sobre puertos; fallo no marca DELIVERED y pérdida
  de lease no se reporta como éxito local. No demuestra commit SQL ni invoca interceptores:
  construye el coordinador sin contenedor para verificar la decisión y orden de llamadas.
- QualityHttpTest: REST Assured positivo/negativo,correlation inválida/duplicada/concurrente,
  413 y observación de health/Prometheus con Awaitility.
- Tests13 y anteriores conservados: PostgreSQL/Kafka/FT reales verifican las garantías que
  mocks no pueden demostrar. Mockito usa mock-maker-subclass sobre interfaces,sin agente inline.

JaCoCo0.8.16 coincide con dependencias del BOM. quarkus-jacoco instrumenta QuarkusTest;
prepare-agent Maven cubre JUnit puros y excluye *QuarkusClassLoader para no instrumentar
dos veces. Ambos escriben jacoco-quarkus.exec,con reuse-data-file=true solo en perfil test. clean verify borra
datos previos; verify genera reporte HTML/XML/CSV en target/jacoco-report. No se ocultan
paquetes sin cobertura ni se usa jacoco:check con un porcentaje sin justificación.
Configuración basada en la
[guía oficial de cobertura](https://quarkus.io/guides/tests-with-coverage/).

Un porcentaje indica líneas/ramas ejecutadas, no corrección de asserts ni exhaustividad.
Se revisan especialmente ramas de error,duplicados y rollback. Un test que pasa no verifica
comportamiento de Azure ni una ejecución remota de GitHub. Failsafe conserva skipITs=true;
el smoke del jar se ejecuta con un script independiente, no con una suite Failsafe inventada.

## GitHub Actions y reproducción local

Workflow real `.github/workflows/banking-ci.yml`: push/pull_request,contents:read,
ubuntu-24.04,Temurin21,cache Maven,timeout20min,Compose suministrado y Wrapper clean verify.
Acciones checkout/setup-java/upload-artifact v4 fijadas a SHA completo,verificado con
git ls-remote en sus repositorios. No hay interpolación de título/body PR en shell ni
pull_request_target privilegiado. Referencia de
[seguridad de GitHub Actions](https://docs.github.com/en/actions/reference/security/secure-use).

Scanner y fixture negativa preceden a infraestructura; tras verify se exige XML de cobertura
existente y se ejecuta `lab14-runtime.sh` con banking_test. Este script crea topics con los
scripts suministrados,arranca solo su proceso jar,comprueba prod,smoke y apagado≤30s,y falla
si hay ERROR en el log JSON o falta el mensaje de cierre completo. Solo señala su PID propio.
Informes Surefire/Failsafe/JaCoCo y target/lab14 se guardan7días con always(); logs Compose se
imprimen si falla el job. Cleanup always ejecuta down --volumes --remove-orphans sobre
COMPOSE_PROJECT_NAME=banking-ci en runner efímero. Esa eliminación de volúmenes no es un
comando de limpieza para el entorno local con datos del usuario.

```bash
java -version
./mvnw -version
bash scripts/lab14-quality.sh
bash scripts/up.sh
./mvnw -B clean verify
test -s target/jacoco-report/jacoco.xml
LAB14_JDBC_URL=jdbc:postgresql://localhost:5432/banking_test bash scripts/lab14-runtime.sh
# Abrir target/jacoco-report/index.html para revisar ramas por paquete.
```

Estado remoto: NO CONFIRMADO. Se modificó y validó YAML local, sin push ni ejecución de
Actions en esta sesión. actionlint local valida sintaxis/expresiones del workflow;
ShellCheck se desactivó porque no estaba instalado. bash -n verifica sintaxis de scripts.
Esto no demuestra que el runner remoto ya haya pasado ni que un servicio externo esté disponible.

Smoke del jar local con configuración externa ficticia, puerto libre y bind loopback:

```bash
QUARKUS_DATASOURCE_JDBC_URL=jdbc:postgresql://localhost:5432/banking \
QUARKUS_DATASOURCE_USERNAME=banking QUARKUS_DATASOURCE_PASSWORD=banking_local \
KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
java -Dquarkus.http.host=127.0.0.1 -Dquarkus.http.port=8082 \
  -Dquarkus.rest-client.lab06-provider.url=http://localhost:8082 \
  -jar target/quarkus-app/quarkus-run.jar > /tmp/banking-lab14-jar.log 2>&1
# Otra terminal, con topics dev09/11/12/13 creados por sus scripts:
BASE_URL=http://localhost:8082 bash scripts/lab14-smoke.sh --prod
```

El smoke exige cuotas correctas,correlation400,importe400,payload413,healthUP y métrica.
--prod añade404 para ingreso crudo11 y experimento de proveedor13 antes de cualquier efecto.
Authorization del smoke es un texto sintético para comprobar que no se registra,no un login.
Revisar el log JSON por correlationId y confirmar que lab14-sensitive-fixture no aparece.
El Dockerfile.jvm suministrado conserva Java21,fast-jar en4 capas y USER185; no se cambió
ni se afirma build/run de imagen. Necesita configuración externa y conectividad a Compose.

## Azure y alternativas

[Ejemplos separados](../examples/azure/README.md): FeeFunction.java.example y apim-policy.xml.
No son parte del POM principal ni se instalaron SDKs/recursos. XML bien formado no valida el
motor APIM y la función no se compiló/desplegó. Se explica JWT/rol/cuota y límites de FUNCTION
key frente a identidad. No se introducen Jenkins ni servicios cloud reales.

Java aporta polimorfismo/records/BigDecimal y estrategia pura. Quarkus aporta CDI/REST,
interceptores,telemetría y contexto; JUnit/Mockito no sustituyen esa infraestructura en un test
puro. Laravel usaría estrategias vía contenedor y middleware con contexto/log explícito;
NestJS usaría providers/interfaces y interceptor HTTP,propagando el contexto asíncrono.
En los tres casos un identificador técnico no concede autorización ni una métrica garantiza
consistencia financiera.

## Resultados esperados y observados

Esperados: STANDARD100.50→1.01,PREMIUM→0.25;400 para importe/correlation inválidos;413
para70KB;UUID sin fuga entre requests;logs JSON sin credenciales;healthUP,métrica por plan;
reporte combinado sin gate arbitrario;workflow local válido y estado remoto no confirmado.

Observado preliminar: focal inicial8 tests/1 fallo de parsing404;corregido sin reducir assertions.
Focal final9 tests/0 fallos/0 errores/0 omitidos PASS. Scanner positivo y fixture negativa,
XML y actionlint1.7.12 PASS. `./mvnw -B clean verify` final PASS83 tests/0 fallos/0 errores/
0 omitidos,BUILD SUCCESS y170 clases analizadas. Se repitió después de limitar la propiedad
JaCoCo a %test, nuevamente PASS83/0/0/0. La primera configuración global generaba un aviso
en prod porque la extensión solo existe en test;el jar final ya no lo genera. Se omitió
db-kind del comando runtime para usar el driver PostgreSQL inferido al compilar.

Cobertura final:1390/1570 líneas=88.54%,647/907 ramas=71.33%. Las31 líneas de lab14 se
ejecutaron;23/36 ramas. Hay ramas no ejecutadas,por ejemplo algunas configuraciones inválidas
de estrategias;no se ocultan ni se añaden tests mecánicos para alcanzar un porcentaje.
HTML/XML/CSV en target/jacoco-report,datos en target/jacoco-quarkus.exec.

Smoke funcional previo a la corrección de cierre PASS:cotizaciones correctas,400,413,health live/ready UP y métrica
custom. Los endpoints de ingreso crudo11 y experimento13 devolvieron404 sin efectos.
Correlation `4731fd86-fe5c-49b0-9f0f-6e22d3aefb6f` quedó en respuesta y log. Se parsearon
6 logs JSON HTTP con los tres campos MDC;Authorization sintético ausente. Sin ERROR ni
propiedades desconocidas durante operación. Queda un aviso de Gauge HTTP ya registrado en
Micrometer;no afecta la evidencia del contador custom ni se silencia para ocultarlo.
SQL dev conservó4 cuentas/6 operaciones de13,sin escritura por cotización o negativos.

Workflow validado localmente con actionlint1.7.12,ShellCheck desactivado;scanner y XML PASS.
Docker Compose healthy al finalizar. El contenedor huérfano previo advertido por up.sh se
conservó. Proceso jar propio detenido;no se borraron volúmenes/datos locales. Diagnósticos
previos lab10 archivados en /tmp/banking-lab-evidence/lab14-before-clean antes de clean.
Logs /tmp/banking-lab14-*.log,reportes target/surefire-reports y target/jacoco-report.
GitHub Actions remoto NO CONFIRMADO. Azure,imagen Docker,debugger y auditoría SAST/SCA
integral NOT RUN. No hay recursos cloud creados. No existe un spec posterior en el índice.

El segundo apagado manual reveló42 ERROR al disparar nuevos ticks contra JPA cerrado;
la ausencia de ERROR antes de parar no cubría ese límite. Se añadió ApplicationNotRunning
a las tres tareas, y otro clean verify pasó83/0/0/0. `lab14-runtime.sh` ya comprobó el jar
corregido sobre banking:6 logs HTTP válidos y cierre completo en12.679s,sin ERROR.
Correlation de ese smoke:2ee4d1e9-dcef-4290-bc34-34953b98ae9e. La comprobación fue con colas
sin trabajo pendiente;no se afirma drenaje de I/O ya iniciado ni apagado de otros procesos.
Log corregido en target/lab14/runtime.jsonl y copia /tmp/banking-lab14-runtime-dev.jsonl;
reporte de suite /tmp/banking-lab14-verify-lifecycle.log.

Comprobación definitiva del paso de CI local:
`LAB14_JDBC_URL=jdbc:postgresql://localhost:5432/banking_test bash scripts/lab14-runtime.sh`
PASS. El jar arrancó en prod,completó smoke y cerró en12.627s con0 ERROR. Correlation
`cc9d1793-e120-4617-8867-0d2333bd8e82`;6 logs HTTP JSON válidos y Authorization sintético
ausente. SQL banking_test conservó0 cuentas/operaciones/notificaciones. El workflow incluye
este script y guarda target/lab14/runtime.jsonl;log del comando en
/tmp/banking-lab14-runtime-ci-local.log. PostgreSQL/Kafka healthy,ningún proceso propio activo.
La cobertura indicada corresponde al último clean verify,después del predicado de ciclo de
vida. GitHub Actions remoto permanece NO CONFIRMADO;los83 tests y el jar sí se ejecutaron aquí.

## Entrevista final: preguntas con respuestas

1. ¿Qué problema real resolvió SOLID aquí? El dispatcher dejó de depender de excepciones del proveedor; el adaptador protege el contrato del puerto.
2. ¿Por qué Strategy y no un switch con fórmulas? Cada fórmula tiene un contrato/test propio; seleccionar plan no mezcla su cálculo.
3. ¿Cuándo sirve Mockito? Para decisiones e interacciones del coordinador; PostgreSQL/Kafka reales prueban locks,commit y redelivery.
4. ¿BDD implica otra librería de escenarios? No; given/when/then expresa comportamiento y aquí se usa BDDMockito con JUnit.
5. ¿80% de cobertura garantiza calidad? No; faltan el valor de asserts,negativas y fallos entre sistemas. Se revisan ramas e invariantes.
6. ¿Correlation ID es autenticación? No; solo identifica ejecución. Debe validarse y no usarse como tag de alta cardinalidad.
7. ¿Readiness UP prueba una transferencia? No; indica checks operacionales. Conservación,rollback e idempotencia necesitan evidencia propia.
8. ¿UUID y JWT bastan contra BOLA? No; backend debe comprobar permisos y pertenencia sobre cada cuenta.
9. ¿Qué hace CI si falla verify? Recoge informes/logs y siempre intenta limpiar infraestructura efímera; el fallo sigue siendo fallo.
10. ¿Un YAML válido o un ejemplo APIM significa despliegue probado? No; hay que distinguir validación local,ejecución remota y aprovisionamiento real.

Glosario: Strategy=fórmula intercambiable;Adapter=traducción de frontera;Repository=puerto
de persistencia;MDC=contexto de log;cardinalidad=cantidad de combinaciones de etiquetas;
BOLA=autorización rota por objeto;coverage=ejecución de código medida, no validez del negocio.

Ejercicio sin solución: añade una tercera política de comisión con exención según un atributo
explícito,prueba borde/redondeo/negativa y define métricas sin incluir identidades del cliente.
Explica qué controles faltan antes de cobrarla realmente en una transferencia atómica.
