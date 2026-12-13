# LAB08 — Caché de productos y memoria

## Problema y alcance

Distinguir alta asignación temporal de retención real, comparar caché sin límite con Caffeine
acotada y observar ThreadLocal en workers vivos. Dependencia00 PASS; skills java-runtime-lab,
banking-verification, learning-guide. No hay endpoint HTTP, SQL ni datos de clientes.
Todos los payloads son byte[] sintéticos creados en un proceso hijo. El OOM nunca se solicita
al proceso Quarkus ni al test runner. Se agrega Caffeine administrada por el BOM existente.

## Lectura de30/60/120 minutos

- 30: MemoryExperiment, modos y script; comparar stderr y número de entradas.
- 60: heap_info/class_histogram/Thread.print, logs GC y retained ThreadLocal frente a limpieza.
- 120: JFR, heap dump sintético, G1/ZGC, limitaciones y entrevista de diagnóstico.

```mermaid
flowchart LR
    SCRIPT[lab08-memory.sh] --> CHILD[Hijo Java: Xmx64MiB y timeout]
    CHILD --> MODE[Temporal / cache / ThreadLocal]
    TOOLS[jcmd jstat JFR] -->|PID anunciado por hijo| CHILD
    CHILD --> OUT[target/lab08-UUID: solo fixtures]
```

## Contrato CLI y límites

`MemoryExperiment.main` recibe exactamente un modo:
TEMPORARY, UNBOUNDED, BOUNDED, THREAD_LOCAL o THREAD_LOCAL_CLEANED.
Script `scripts/lab08-memory.sh` comprueba herramientas, compila y construye classpath;
no afirma que ese compile con -DskipTests ejecute tests: la regresión se hace aparte con verify.
Crea directorio único target/lab08-XXXXXXXX, anuncia ARTIFACTS y ejecuta:

- TEMPORARY G1:5000 arreglos de64KiB; una raíz volatile conserva solo el último.
- BOUNDED G1:5000 inserts, maximumSize64, cleanUp periódico; al terminar exige <=64 entradas.
- THREAD_LOCAL G1:4 workers guardan4MiB cada uno y esperan señal de liberación.
- THREAD_LOCAL_CLEANED G1: mismo trabajo, remove antes de esperar; objeto se creó en método
  separado para no conservarlo como variable local viva en el frame bloqueado.
- BOUNDED ZGC generacional Java21: mismo fixture y capacidad, otra política GC.
- UNBOUNDED G1: HashMap conserva5000 arreglos, supera Xmx64m y debe terminar con exit3 y
  OutOfMemoryError: Java heap space. ExitOnOutOfMemoryError registra el fallo desde la JVM sin depender del handler Java. Timeout25s limita incluso un fallo inesperado del experimento.

Hijos de diagnóstico: timeout35s; -Xms32m -Xmx64m -XX:MaxMetaspaceSize=64m
-XX:ReservedCodeCacheSize=32m. Worker ThreadLocal espera máximo25s. El padre recibe READY+PID
por pipe y captura solo ese hijo; no busca ni adjunta procesos ajenos. Después manda release
por stdin, espera exit0 y resume JFR. El programa recoge los cuatro Future al liberar workers.
Los artefactos quedan en target, ignorado por Git; no deben tratarse como datos productivos.

## Archivos, métodos y Java vs framework

`src/main/java/com/banking/lab08/MemoryExperiment.java` es Java puro con Caffeine:
main selecciona caso; payload construye bytes sintéticos; populateLocal asigna una raíz en
ThreadLocal; ready anuncia PID y espera orden del padre. No usa CDI/JPA, no recibe secretos.
root volatile hace escapar objetos para que no se elimine trivialmente la asignación por JIT;
no implica que todo el rendimiento/JIT esté controlado como en un benchmark.

`scripts/lab08-memory.sh` usa el Maven Wrapper para classpath y timeout para procesos;
GC logs van a archivos separados. jfr configure genera un perfil mínimo y jcmd inicia JFR y ejecuta GC.heap_info,
GC.class_histogram, Thread.print, GC.heap_dump (solo Caffeine/G1) y JFR.dump/stop.
jstat -gc toma3 muestras a100ms. jfr summary valida/describe cada grabación.
La asignación intensa ocurre ANTES de READY: sus GC se ven en Xlog; JFR observa la fase
posterior de diagnóstico y GCs provocadas por herramientas, no toda la construcción inicial.

## Heap, raíces y colectores

Heap guarda objetos; stack contiene frames/variables de cada thread; metaspace guarda
metadatos de clases y no forma parte de Xmx; code cache conserva código compilado JIT.
GC roots incluyen threads vivos, variables activas y referencias estáticas. Un objeto
alcanzable desde HashMap root o ThreadLocal de un worker vivo no es basura aunque se agote heap.
Una clave ThreadLocal débil no garantiza liberar su valor inmediatamente; remove es explícito.
Caffeine tiene política de eviction y capacidad de entradas, no un límite exacto en bytes.
Aquí todas pesan igual, pero en producción considerar maximumWeight/weigher si corresponde.

Generaciones separan objetos por edad; la alta asignación temporal puede ser normal si la
recolección recupera memoria. G1 organiza regiones y tiene pausas STW; ZGC generacional21
realiza mucho trabajo concurrente con pausas breves, pero tampoco elimina CPU/memoria de GC.
No comparar colectores solo por una captura de used heap. Xmx es heap, no RSS total:
stacks, buffers, metaspace, code cache y memoria nativa también cuentan.
JIT calienta/compila y escape analysis puede eliminar objetos que no escapan; estas demos
usan raíces observables y no prometen representar una carga productiva.

GC.class_histogram y heap_dump pueden inducir GC/pausas. Thread.print y JFR añaden
perturbación. Un heap dump real puede contener secretos y datos personales: el único dump
creado aquí pertenece a fixtures sintéticas aisladas. Diagnóstico productivo requiere permisos,
capacidad, retención segura y elección cuidadosa de ventanas; no adjuntar arbitrariamente PIDs.

## Comandos reproducibles y observación

```bash
bash scripts/lab08-memory.sh
./mvnw -B verify
# El script anuncia el directorio real; sustituir RUTA y PID del propio hijo:
jcmd PID GC.heap_info
jcmd PID GC.class_histogram
jcmd PID Thread.print
jstat -gc PID 100 3
jcmd PID GC.heap_dump RUTA/synthetic.hprof
jcmd PID JFR.start name=lab08 settings=RUTA/synthetic.jfc
jcmd PID JFR.dump name=lab08 filename=RUTA/capture.jfr
jcmd PID JFR.stop name=lab08
jfr summary RUTA/capture.jfr
```

Los comandos manuales son referencia; el script ejecuta las variantes reales con el PID
anunciado. No habrá proceso vivo después de completar la script. No reemplazar PID por uno
de Quarkus del usuario. JFR puede inspeccionarse con JDK Mission Control; inspección gráfica
no ejecutada en esta sesión. Debugger propuesto: ejecutar hijo con heap limitado y JDWP
solo local en un puerto libre; breakpoint tras poblar cache/ThreadLocal, sin provocar OOM en IDE.

## Equivalencias Laravel y NestJS

En Laravel/PHP un request tradicional suele tener ciclo de vida corto, pero workers Horizon,
Octane y caches globales pueden retener datos entre jobs; worker vivo + raíz sigue reteniendo.
En NestJS, un provider singleton/Map global también retiene referencias; GC de V8 no elimina
objetos alcanzables. Worker threads/AsyncLocalStorage tienen límites/contextos distintos de
ThreadLocal Java. Caches con TTL/capacidad siguen siendo necesarias en los tres entornos.
Las herramientas jcmd/jstat/JFR son de JVM, no equivalentes literales de PHP o Node.

## Esperados y observados

Esperado: TEMPORARY termina con memoria recuperable; BOUNDED <=64 y exit0 en G1/ZGC;
ThreadLocal retenido conserva aproximadamente16MiB adicionales de payload frente a limpio;
UNBOUNDED termina con OOM/exit3; todas las capturas corresponden a procesos hijos y quedan
trazas GC/JFR/histograma.
Primera ejecución: diagnósticos PASS pero script FAIL al exigir mensaje completo de OOM;
el UncaughtExceptionHandler también agotó heap. Se añadió ExitOnOutOfMemoryError: repetición
PASS con mensaje JVM explícito y exit3. No se eliminó la comprobación del OOM.
El perfil JFR estándar mostró SystemProcess: se sustituyó por perfil mínimo desde --input none,
sin eventos de procesos/entorno/propiedades, y se limpió el entorno de hijos con env -i.
Las grabaciones/dumps binarios previos generados por esta sesión se retiraron; no se tocaron
archivos del usuario. El script comprueba que esos eventos no tengan registros.
Histogramas iniciales (textos conservados): total29,797,424B con ThreadLocal frente a13,008,216B
limpio; byte[]25,704,712B vs8,927,248B, diferencia~16MiB como el payload retenido esperado.
Caffeine64 entradas; heap dump sintético21,951,913B. G1 GC final sin límite:59M->59M(64M),
la raíz impide recuperar; ZGC generacional completó BOUNDED. Resultados finales se registran
con el perfil mínimo: PASS las6 ejecuciones en target/lab08-G3AJj3NW.
JFR SystemProcess/InitialEnvironmentVariable/InitialSystemProperty:0 eventos en cada grabación.
Byte[] final25,659,832B retenidos vs8,882,584B limpiados; Caffeine64 en G1 y ZGC;
OOM nativo explícito exit3 confirmado. Scripts final y verificación Maven:
/tmp/banking-lab08-memory-synthetic.log, /tmp/banking-lab08-verify.log.
`./mvnw -B verify` PASS44 tests,0 fallos/errores/omitidos; jar generado. Los experimentos
CLI se validaron por script, no se añaden tests que solo repliquen su implementación.

## Alternativas y límites

Aumentar Xmx puede retrasar un leak pero no elimina una raíz sin límite. WeakReference no
sustituye una política de caché; puede desaparecer justo cuando se necesita. Caffeine acota
retención, no todo el uso nativo. No hay benchmark ni diagnóstico de un proceso real del usuario.
Los IDs/PIDs cambian entre ejecuciones; el script sincroniza READY por pipe, no por sleep.
Glosario: retained=alcanzable por raíz; STW=threads de aplicación pausados; humongous=asignación
grande según regiónG1; RSS=memoria residente; allocation rate=bytes asignados por tiempo.

## Preguntas y respuestas

1. ¿Por qué temporal no es leak? Solo se retiene el último arreglo; anteriores se vuelven basura.
2. ¿Por qué GC no libera HashMap? Sus valores siguen alcanzables desde root estática.
3. ¿Xmx limita RSS? No; solo heap, hay otras áreas nativas/JVM.
4. ¿maximumSize limita bytes? No, entradas; usar peso si tamaños variables importan.
5. ¿Por qué remove ThreadLocal? Libera referencia del worker vivo de forma explícita.
6. ¿Qué cambia ZGC? Política de recolección, no alcanzabilidad ni capacidad de una caché sin límite.
7. ¿Histogram detecta raíz exacta? Muestra clases/tamaños; un dump permite analizar rutas a raíces.
8. ¿Qué mide JFR aquí? La fase de diagnóstico posterior a READY, no toda la carga inicial.
9. ¿Un Full GC prueba fuga? No; comparar retención, cargas y raíces a lo largo del tiempo.
10. ¿Por qué OOM solo hijo? Mantiene intacta la JVM de aplicación y acota recursos/impacto.

## Ejercicio sin solución

Cambia las fixtures para que cada valor tenga tamaño diferente y diseña un límite por peso.
Predice cómo cambiarían histogramas y por qué contar entradas no basta; ejecuta únicamente
en un hijo con heap y timeout explícitos, conservando las capturas anteriores.

Capturas finales08 archivadas antes de clean verify en /tmp/banking-lab-evidence/lab08-G3AJj3NW.
