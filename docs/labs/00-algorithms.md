# Lab 0 — Problemas de pruebas técnicas, búsquedas y ordenamientos

## Objetivo y recorrido de estudio

Practicar cómo resolver, explicar y probar algoritmos con Java 21 antes de trabajar
con Quarkus. Complementa el [bootstrap](00-bootstrap.md); ambos conservan su contenido.
Todos los ejemplos están implementados en `src/main/java/com/banking/lab00/`.
Solo necesitas Java 21 y el Maven Wrapper del repositorio; JUnit ya está incluido.

| Tiempo disponible | Recorrido sugerido |
|---|---|
| 30 minutos | Contratos → Two Sum → búsquedas → ejecutar demo y tests |
| 60 minutos | Agregar los otros cinco problemas → inserción → merge sort |
| 120 minutos | Estudiar los cinco ordenamientos → leer tests → preguntas → ejercicio |

En una entrevista: aclara las entradas y salidas, muestra un ejemplo, propone fuerza
bruta, explica su costo, mejora la solución y comprueba casos límite. Practica aquí
antes de la evaluación; durante una evaluación supervisada no uses IA.

## Archivos y contratos

| Archivo en `src/main/java/com/banking/lab00/` | Métodos que debes recorrer |
|---|---|
| `InterviewProblems.java` | `twoSum`, `isPalindrome`, `areAnagrams`, `frequencies`, `frequenciesStream`, `hasBalancedBrackets`, `maximumSubarraySum` |
| `SearchAlgorithms.java` | `linearSearch`, `binarySearch` |
| `SortAlgorithms.java` | `bubbleSort`, `selectionSort`, `insertionSort`, `mergeSort`, `quickSort`; auxiliares `partition`, `copy`, `swap` |
| `AlgorithmsDemo.java` | `main`: ejecuta todos los ejemplos con datos sintéticos |

Pruebas: `src/test/java/com/banking/lab00/AlgorithmsTest.java`. La especificación está
en [specs/00-algorithms.md](../../specs/00-algorithms.md).

Recorrido: `main` o JUnit → función pura → resultado en memoria. No existen endpoints,
payloads HTTP, SQL, eventos, consumidores ni límites transaccionales en este lab.
Cada llamada usa variables locales; no hay efectos sobre otros labs.

- `null` produce `NullPointerException` mediante `Objects.requireNonNull`.
- Un arreglo vacío es válido; cada sección define su resultado.
- Las búsquedas retornan el primer índice, empezando en 0, o `-1` si no existe.
- La búsqueda binaria requiere entrada ascendente. No la ordena ni la valida:
  verificar todo el arreglo en cada consulta agregaría O(n).
- Los ordenamientos retornan una copia nueva; preservan entrada y multiplicidades.
- Los strings se comparan exactamente por puntos de código Unicode. No se eliminan
  espacios, no se cambia el caso y no se normalizan representaciones Unicode.
- Son ejercicios sobre enteros y texto, no cálculos de dinero.

## 1. Two Sum: encontrar dos valores que sumen un objetivo

**Enunciado.** Dados un arreglo y un objetivo, devuelve dos índices distintos cuyos
valores sumen ese objetivo. Si no hay pareja, devuelve `Optional.empty()`.

```java
InterviewProblems.twoSum(new int[]{2, 7, 11, 15}, 9);
// Optional[IndexPair[first=0, second=1]]
InterviewProblems.twoSum(new int[]{3, 3}, 6);
// Optional[IndexPair[first=0, second=1]]
InterviewProblems.twoSum(new int[]{3}, 6);
// Optional.empty: no puedes reutilizar la posición 0
```

**Solución.** Fuerza bruta compara cada pareja: O(n²) tiempo y O(1) espacio.
`twoSum` recorre una vez y guarda en un `HashMap` el primer índice de cada valor.
Antes de insertar el actual, busca `objetivo - actual` entre los anteriores.

| Índice | Valor | Complemento | Mapa antes de buscar | Acción |
|---|---|---|---|---|
| 0 | 2 | 7 | `{}` | Guardar `2 → 0` |
| 1 | 7 | 2 | `{2 → 0}` | Devolver `(0, 1)` |

Invariante: el mapa contiene únicamente posiciones anteriores; así no se usa dos
veces el mismo elemento. `putIfAbsent` conserva la primera aparición. Si existen
varias soluciones, gana la primera hallada al recorrer el segundo índice y después
el primer índice disponible para su complemento.

El objetivo es `long`. Antes de restar se comprueba si el complemento cabe en `int`:
`target` debe estar entre `(long) current + Integer.MIN_VALUE` y
`(long) current + Integer.MAX_VALUE`. Esto también evita desbordar si el objetivo
es `Long.MIN_VALUE` o `Long.MAX_VALUE`. Dos `Integer.MAX_VALUE` sí suman 4294967294.
Tiempo O(n) esperado con hash; espacio O(n). El hash no garantiza costo constante
para toda distribución posible de claves.

## 2. Palíndromo con dos punteros

**Enunciado.** Determina si el texto se lee igual desde ambos extremos.

```java
InterviewProblems.isPalindrome("reconocer"); // true
InterviewProblems.isPalindrome("java");      // false
InterviewProblems.isPalindrome("😀a😀");    // true
InterviewProblems.isPalindrome("");          // true
InterviewProblems.isPalindrome("Reconocer"); // false: comparación exacta
```

**Solución.** `isPalindrome` convierte a `int[]` con `text.codePoints().toArray()`.
Compara las posiciones izquierda y derecha y las acerca hasta que se crucen.
Para `reconocer`: `r/r → e/e → c/c → o/o`; el centro `n` no requiere comparación.

```java
for (int left = 0, right = points.length - 1; left < right; left++, right--) {
    if (points[left] != points[right]) return false;
}
return true;
```

Invariante: todo lo que quedó fuera de los punteros ya coincide. Tiempo O(n),
espacio O(n) por el arreglo de puntos de código. Con `charAt` usaríamos O(1)
espacio, pero podríamos separar un emoji en dos unidades UTF-16. Un punto de código
no equivale siempre a un carácter visual: secuencias con combinadores o emojis
compuestos requieren otro contrato si se desea comparar grafemas.

## 3. Anagramas contando repeticiones

**Enunciado.** Determina si dos textos contienen los mismos puntos de código con
las mismas frecuencias, aunque aparezcan en distinto orden.

```java
InterviewProblems.areAnagrams("amor", "roma"); // true
InterviewProblems.areAnagrams("aab", "abb");   // false
InterviewProblems.areAnagrams("", "");         // true
InterviewProblems.areAnagrams("ab", "a b");   // false
```

**Solución.** `areAnagrams` cuenta el primer string, resta cada punto del segundo
y elimina las claves cuyo contador llega a cero. Una clave ausente provoca `false`;
al finalizar debe quedar el mapa vacío.

`amor` genera `{a:1, m:1, o:1, r:1}`; procesar `roma` elimina `r`, `o`, `m`, `a`.
En `aab/abb`, después de consumir `a` y `b`, el segundo `b` ya no tiene contador.
Invariante: el mapa contiene las apariciones del primero que falta consumir.

Tiempo esperado O(n + m); espacio O(n + m) en esta implementación, porque materializa
ambos arreglos de puntos de código, además del mapa. Ordenar ambos textos sería
una alternativa de O(n log n + m log m). `"é"` y `"e\u0301"` no se consideran iguales:
la normalización Unicode no forma parte del contrato.

## 4. Tabla de frecuencias: Collections y contraste con Stream

**Enunciado.** Cuenta cuántas veces aparece cada entero, conservando el orden de
su primera aparición.

```java
InterviewProblems.frequencies(new int[]{4, 2, 4, 3, 2, 4});
// {4=3, 2=2, 3=1}
InterviewProblems.frequencies(new int[]{}); // {}
```

**Solución imperativa.** `LinkedHashMap` conserva el orden de inserción:

```java
Map<Integer, Integer> counts = new LinkedHashMap<>();
for (int value : values) counts.merge(value, 1, Integer::sum);
return counts;
```

`merge` inserta 1 si no existe clave y suma al contador si ya existe.
Un `HashMap` no ofrece el orden exigido. Un `TreeMap` ordenaría por valor de clave,
que sería un contrato diferente. Invariante: el mapa cuenta exactamente el prefijo leído.
Tiempo esperado O(n), espacio O(k), donde k es el número de valores distintos.

`frequenciesStream` resuelve el mismo problema:

```java
return Arrays.stream(values).boxed().collect(Collectors.toMap(
    value -> value, value -> 1, Integer::sum, LinkedHashMap::new));
```

`boxed` transforma `int` en `Integer`; la tercera función combina duplicados y la
cuarta selecciona el mapa. La versión con `for` facilita seguir cada actualización;
la versión Stream expresa una recolección. Los tests verifican igualdad y orden.
No se mide ni se afirma que una sea más rápida.

## 5. Delimitadores balanceados con una pila

**Enunciado.** Comprueba anidación de `()[]{}`. Solo esos seis símbolos son válidos.
El string vacío está balanceado; letras y espacios invalidan la entrada.

```java
InterviewProblems.hasBalancedBrackets("{[()]}"); // true
InterviewProblems.hasBalancedBrackets("([)]");   // false
InterviewProblems.hasBalancedBrackets("((");     // false
InterviewProblems.hasBalancedBrackets("(a)");    // false
```

**Solución.** `hasBalancedBrackets` usa `ArrayDeque<Character>` como pila LIFO.
Al abrir, guarda el cierre esperado; al cerrar, debe coincidir con el último esperado.

| Símbolo de `{[()]}` | Pila después, cima a la izquierda |
|---|---|
| `{` | `}` |
| `[` | `] }` |
| `(` | `) ] }` |
| `)` | `] }` |
| `]` | `}` |
| `}` | vacía |

Invariante: la pila representa los cierres pendientes en orden inverso a la apertura.
Contar únicamente aperturas y cierres falla con `([)]`. Se comprueba `isEmpty` antes
de `pop` para tratar un cierre sin apertura como `false`. Tiempo O(n), espacio O(n)
en el peor caso. Se elige `ArrayDeque` para la pila local sin sincronización heredada.

## 6. Suma máxima de un subarreglo contiguo: Kadane

**Enunciado.** Devuelve la mayor suma entre todos los subarreglos contiguos no vacíos.
La entrada vacía devuelve `OptionalLong.empty()`.

```java
InterviewProblems.maximumSubarraySum(new int[]{-2, 1, -3, 4, -1, 2, 1, -5, 4});
// OptionalLong[6]: subarreglo [4, -1, 2, 1]
InterviewProblems.maximumSubarraySum(new int[]{-8, -2, -5});
// OptionalLong[-2], no 0: el subarreglo no puede estar vacío
```

**Solución.** Fuerza bruta puede enumerar inicios y finales acumulando sumas en O(n²).
`maximumSubarraySum` conserva `endingHere` (mejor suma que termina justo aquí) y
`best` (mejor suma de todo el prefijo):

```java
endingHere = Math.max(values[index], endingHere + values[index]);
best = Math.max(best, endingHere);
```

| Valor | endingHere | best |
|---|---|---|
| -2 | -2 | -2 |
| 1 | 1 | 1 |
| -3 | -2 | 1 |
| 4 | 4 | 4 |
| -1 | 3 | 4 |
| 2 | 5 | 5 |
| 1 | 6 | 6 |
| -5 | 1 | 6 |
| 4 | 5 | 6 |

Si extender el prefijo empeora el resultado, se empieza de nuevo en el actual.
Inicializar desde el primer elemento conserva la respuesta correcta para negativos.
Tiempo O(n), espacio O(1). `long` alcanza para sumar cualquier arreglo Java de `int`;
no se usa `int` como acumulador. Esta variante devuelve la suma, no los índices.

## 7. Algoritmos de búsqueda

### Lineal: recorrer hasta encontrar

```java
SearchAlgorithms.linearSearch(new int[]{5, 1, 4, 2}, 4); // 2
SearchAlgorithms.linearSearch(new int[]{5, 1, 4, 2}, 9); // -1
```

`linearSearch`: compara posición 0 (`5`), 1 (`1`) y 2 (`4`), donde retorna.
Invariante: antes del índice actual no hay coincidencia. Funciona sin ordenar,
con repetidos y con negativos. Mejor caso O(1), peor O(n), espacio O(1).

### Binaria: reducir a la mitad

```java
SearchAlgorithms.binarySearch(new int[]{1, 2, 2, 4, 5}, 2); // 1
SearchAlgorithms.binarySearch(new int[]{1, 2, 2, 4, 5}, 3); // -1
```

`binarySearch` implementa un límite inferior: busca la primera posición con valor
mayor o igual al objetivo. El intervalo pendiente es `[left, right)`; `right` puede
ser `length`, pero nunca se lee esa posición.

```java
while (left < right) {
    int middle = left + (right - left) / 2;
    if (sorted[middle] < target) left = middle + 1;
    else right = middle;
}
return left < sorted.length && sorted[left] == target ? left : -1;
```

Traza para buscar `2`: `[0,5)` → medio 2, valor 2, `right=2` → medio 1,
valor 2, `right=1` → medio 0, valor 1, `left=1`. Termina y devuelve 1.
Cuando encuentra un igual sigue buscando hacia la izquierda: por eso devuelve el
primero. `left + (right-left)/2` evita sumar dos índices grandes.
Tiempo O(log n) para n ≥ 2, espacio O(1); vacío devuelve -1.

| Situación | Elección y costo |
|---|---|
| Una consulta y datos desordenados | Lineal O(n) |
| Muchas consultas y datos ya ordenados | Binaria O(log n) por consulta |
| Desordenados, ordenar una vez para muchas consultas | Merge O(n log n), después binaria; índices de la copia ordenada |
| Solo necesitas pertenencia | Un HashSet puede dar consulta O(1) esperada con memoria adicional |

Ordenar para una sola consulta puede costar más que recorrer. El índice en una copia
ordenada no representa la posición en el arreglo original.

## 8. Algoritmos de ordenamiento resueltos

Todos reciben `int[]`, retornan una copia ascendente y conservan duplicados.
Ejemplo común ejecutado en la demo:

```java
int[] values = {5, 1, 4, 2, 2};
SortAlgorithms.bubbleSort(values);    // [1, 2, 2, 4, 5]
SortAlgorithms.selectionSort(values); // [1, 2, 2, 4, 5]
SortAlgorithms.insertionSort(values); // [1, 2, 2, 4, 5]
SortAlgorithms.mergeSort(values);     // [1, 2, 2, 4, 5]
SortAlgorithms.quickSort(values);     // [1, 2, 2, 4, 5]
// values conserva [5, 1, 4, 2, 2]
```

### Burbuja — `bubbleSort`

Compara vecinos e intercambia si están invertidos. Cada pasada coloca el máximo
pendiente al final. Sobre `[5,1,4,2,2]`:

```text
Pasada 1: [1, 4, 2, 2, 5]
Pasada 2: [1, 2, 2, 4, 5]
Pasada 3: no hay intercambios; termina
```

El límite `end` disminuye: el sufijo ya está ordenado. El booleano `changed` permite
terminar anticipadamente. Solo intercambia cuando `>`; conserva orden relativo de iguales.
Es fácil de explicar y costoso para entradas grandes.

### Selección — `selectionSort`

Encuentra el mínimo de la parte pendiente y lo intercambia con la primera posición
pendiente. Traza:

```text
start=0, mínimo 1: [1, 5, 4, 2, 2]
start=1, mínimo 2: [1, 2, 4, 5, 2]
start=2, mínimo 2: [1, 2, 2, 5, 4]
start=3, mínimo 4: [1, 2, 2, 4, 5]
```

Invariante: el prefijo contiene los menores elementos en orden. Hace O(n²)
comparaciones incluso si la entrada ya está ordenada y como máximo n−1 swaps.
No es estable: con identidades `[2a,2b,1]`, el swap produce `[1,2b,2a]`.

### Inserción — `insertionSort`

Como ordenar cartas: toma el siguiente valor, desplaza a la derecha los mayores
y lo inserta en el hueco. Traza:

```text
Insertar 1: [1, 5, 4, 2, 2]
Insertar 4: [1, 4, 5, 2, 2]
Insertar 2: [1, 2, 4, 5, 2]
Insertar 2: [1, 2, 2, 4, 5]
```

Invariante: antes de cada inserción el prefijo está ordenado. La condición
`sorted[previous] > value` desplaza solo mayores, así mantiene estabilidad.
Es útil para arreglos pequeños o casi ordenados; con orden inverso desplaza O(n²).

### Merge sort — `mergeSort`

Divide en mitades, ordena cada una y fusiona dos secuencias ordenadas.
La implementación usa intervalos `[start,end)` y un buffer compartido:

```text
[5,1,4,2,2]
→ [5,1] | [4,2,2]
→ [5] [1] | [4] [2] [2]
→ [1,5] | [4] [2,2]
→ [1,5] | [2,2,4]
→ [1,2,2,4,5]
```

Durante cada fusión, se extrae el menor entre las dos cabezas. El prefijo del buffer
ya contiene los menores elementos consumidos en orden. Elegir izquierda con `<=`
conserva estabilidad. `System.arraycopy` copia el segmento fusionado al arreglo.
Hay O(log n) niveles y O(n) trabajo por nivel; costo O(n log n), incluso en el peor caso.
Paga memoria O(n) para el buffer además de la copia pública.

### Quick sort — `quickSort` y `partition`

Elige el último valor como pivote; `partition` mueve valores `<= pivot` a la izquierda
y finalmente coloca el pivote en su posición. Repite a cada lado.

```text
[5,1,4,2,2], pivote=2
→ [1,2,2,5,4], pivote en índice 2
→ ordenar izquierda [1,2] y derecha [5,4]
→ [1,2,2,4,5]
```

Durante `partition`: `[start,boundary)` contiene valores `<= pivot`,
`[boundary,index)` valores `> pivot`, y el resto todavía no se examinó.
El pivote divide regiones; no significa que cada región ya esté ordenada.

La implementación recurre solo por el lado menor y procesa el mayor con `while`,
limitando la pila a O(log n). Elegir siempre el último pivote puede seguir costando
O(n²) en arreglos ordenados, inversos o con todos los valores iguales. Ahorrar pila
no elimina ese peor tiempo. El promedio O(n log n) supone un orden de entrada aleatorio;
no se usa pivote aleatorio en este código. No es estable: `[2a,2b,1]` puede invertir
los dos elementos con valor 2. Cambiar el pivote o particionar en tres regiones serían
alternativas; no están implementadas.

### Comparación de estas implementaciones

| Algoritmo | Mejor tiempo | Promedio | Peor | Memoria extra interna, sin copia pública | Estable |
|---|---|---|---|---|---|
| Burbuja con corte | O(n) | O(n²) | O(n²) | O(1) | Sí |
| Selección | O(n²) | O(n²) | O(n²) | O(1) | No |
| Inserción | O(n) | O(n²) | O(n²) | O(1) | Sí |
| Merge | O(n log n) | O(n log n) | O(n log n) | O(n), más pila O(log n) | Sí |
| Quick, último pivote | O(n log n) | O(n log n)* | O(n²) | Pila O(log n) | No |

\* Promedio bajo el supuesto de entradas en orden aleatorio. Costos para n grande;
vacío y un elemento terminan inmediatamente. Todos los métodos públicos agregan
O(n) tiempo y espacio para clonar la entrada. Por tanto, ninguno de estos contratos
públicos usa O(1) memoria total. En quick sort el espacio total es O(n) por esa copia.

Estabilidad significa conservar el orden relativo de elementos con la misma clave.
Con enteros idénticos no se observa su identidad: los tests verifican orden y
multiplicidades; la estabilidad se explica a partir de comparaciones y movimientos.
Para código de aplicación normalmente usa la biblioteca estándar en vez de mantener
un ordenamiento propio. Estos métodos existen para estudiar sus decisiones.

## Java puro frente a Quarkus, Laravel y NestJS

No se necesita `@ApplicationScoped`, `@Inject`, `@Transactional` ni levantar Quarkus.
`record IndexPair` transporta los dos índices; `Optional` modela ausencia sin inventar
un índice válido; `OptionalLong` evita boxing en el resultado de Kadane.
JUnit ejecuta lógica pura con `@Test`, sin `@QuarkusTest`.

| Concepto | Java de este lab | Laravel / PHP | NestJS / TypeScript |
|---|---|---|---|
| Arreglo entero | `int[]`, longitud fija, acceso por índice | array; estructura con claves y costos distintos | `number[]`; números con representación distinta de int |
| Tabla de frecuencias | `LinkedHashMap<Integer,Integer>` | array asociativo o Collection | `Map<number,number>` |
| Ausencia | Optional / OptionalLong / índice -1 documentado | null o resultado explícito | undefined o unión de tipos |
| Pila local | ArrayDeque, push/pop | array, array_push/array_pop | Array, push/pop |
| Función pura | static, variables locales | función o método sin acceso DB | función o método sin providers externos |
| Prueba unitaria | JUnit | PHPUnit / Pest | Jest / Vitest |
| Transformación declarativa | Stream / Collectors | Collection reduce/countBy | reduce y Map |

Los algoritmos se trasladan; las estructuras, igualdad y límites numéricos deben
revisarse en cada lenguaje. No es necesario un controller para practicar una función.

## Comandos, resultados y depuración

Desde la raíz del repositorio:

```bash
./mvnw -B -Dtest=AlgorithmsTest test
java -cp target/classes com.banking.lab00.AlgorithmsDemo
```

El primer comando compila con Maven Wrapper y ejecuta solo los tests de este lab;
no levanta Quarkus, PostgreSQL ni Kafka. El segundo usa las clases ya compiladas y
no requiere dependencias externas en el classpath porque la demo usa solo el JDK.

Salida esperada de la demo:

```text
Two Sum: Optional[IndexPair[first=0, second=1]]
Palindrome: true
Anagrams: true
Frequencies: {4=3, 2=2, 3=1}
Balanced brackets: true
Maximum subarray: OptionalLong[6]
Linear search (4): 2
Binary search (2): 1
Bubble: [1, 2, 2, 4, 5]
Selection: [1, 2, 2, 4, 5]
Insertion: [1, 2, 2, 4, 5]
Merge: [1, 2, 2, 4, 5]
Quick: [1, 2, 2, 4, 5]
Original: [5, 1, 4, 2, 2]
```

Evidencia observada el 2026-12-13, Java OpenJDK 21.0.13.1:

| Comando | Esperado | Observado |
|---|---|---|
| `./mvnw -B -Dtest=AlgorithmsTest test` | Compilar y verificar el nuevo lab | PASS: BUILD SUCCESS; 12 tests, 0 fallos, 0 errores, 0 omitidos |
| `java -cp target/classes com.banking.lab00.AlgorithmsDemo` | Salida del bloque anterior | PASS: 15 líneas iguales al ejemplo, original intacto |
| `git diff --check` | Sin errores de whitespace | PASS |
| Suite completa `./mvnw test` / `./mvnw verify` | Integración de los demás labs | NOT RUN en esta ampliación; no hay cambios de infraestructura |

Logs locales: `/tmp/banking-lab00-algorithms-test.log` y
`/tmp/banking-lab00-algorithms-demo.log`. Reporte JUnit:
`target/surefire-reports/TEST-com.banking.lab00.AlgorithmsTest.xml`.
Maven emitió avisos de APIs obsoletas en fuentes de otros labs; no impidieron compilar.
Más contexto en [PROGRESS](../PROGRESS.md). No se presentan tiempos como benchmarks.

En el IDE, ejecuta `AlgorithmsDemo.main` con breakpoint en `twoSum` para observar
`seen`, en `binarySearch` para seguir `left/right/middle`, y en `partition` para
seguir `boundary/index/pivot`. Para merge observa `buffer` antes de `arraycopy`.
Estos pasos de debugger son propuestos, no ejecutados.

### Qué comprueban los tests

- Ejemplos positivos y negativos, null, vacíos, repetidos, extremos enteros y Unicode.
- `Arrays.sort` como oráculo para los cinco ordenamientos; entrada intacta y copia nueva.
- Binaria frente a lineal sobre datos ordenados, incluyendo extremos y ausencias.
- 200 fixtures de semilla fija: ordenamientos, búsquedas, Two Sum y Kadane;
  fuerza bruta independiente para existencia de pareja y suma máxima.
- Frecuencias for/Stream con resultado y orden de inserción iguales.
- Quick sobre 2000 valores ascendentes y 2000 iguales, formas de partición desfavorables.

No se certifican pruebas de carga, comparaciones de rendimiento ni toda la suite de
infraestructura a partir de estos tests. La verificación es específica del nuevo código.

## Glosario

- **Invariante:** propiedad que sigue siendo cierta en cada paso del bucle.
- **O(n):** crecimiento proporcional al tamaño, sin describir milisegundos concretos.
- **O(log n):** reducir repetidamente el espacio pendiente por un factor constante.
- **Subarreglo:** segmento contiguo; una subsecuencia puede saltar posiciones.
- **LIFO:** el último que entra es el primero que sale.
- **Pivote:** valor usado para particionar quick sort.
- **Oráculo:** resultado de referencia independiente para comprobar una solución.
- **Code point:** punto de código Unicode; puede ocupar dos unidades `char` en UTF-16.

## Preguntas con respuestas

1. **¿Por qué buscar antes de insertar en Two Sum?** Para no emparejar una posición
   consigo misma; un segundo valor igual sí puede usar el índice del primero.
2. **¿Por qué long en Kadane?** Dos enteros válidos pueden sumar más que el máximo int.
3. **¿Por qué Kadane no parte de cero?** El contrato exige un subarreglo no vacío:
   para `[-8,-2,-5]`, la respuesta es -2.
4. **¿Puede binaria trabajar sobre cualquier arreglo?** Necesita orden ascendente;
   sobre datos desordenados no ofrece garantía.
5. **¿Por qué la binaria sigue después de hallar un igual?** Busca la primera
   coincidencia; por eso reduce el límite derecho.
6. **¿HashMap y LinkedHashMap producen la misma tabla?** Pueden tener las mismas
   asociaciones, pero solo aquí LinkedHashMap garantiza el orden de primera aparición.
7. **¿Quick siempre es O(n log n)?** No: el último pivote da O(n²) con entradas
   desfavorables. La recursión por el lado menor limita la pila, no las comparaciones.
8. **¿Los ordenamientos públicos son in place?** No: clonan la entrada. Los bucles
   internos de burbuja/selección/inserción sí usan espacio auxiliar constante.
9. **¿Por qué una pila y no un contador para delimitadores?** El contador pierde
   tipo y anidación; `([)]` tiene cantidades correctas pero orden inválido.
10. **¿Un emoji siempre cuenta como un elemento de texto?** No necesariamente:
    algunos símbolos visibles incluyen varios code points. Este contrato no usa grafemas.

## Ejercicio de réplica, sin solución

Implementa `firstUniqueCodePoint(String text)` que devuelva un `OptionalInt` con el
primer punto de código cuya frecuencia sea 1. Para `"swiss"` devuelve el código de
`'w'`; para `"aabb"` y vacío, ausencia. Debe admitir emojis y rechazar null.

Antes de codificar escribe contrato, solución de fuerza bruta, invariante y costos.
Agrega pruebas y compara dos alternativas. Luego extiende una copia de Kadane para
devolver también inicio y fin exclusivo, definiendo cómo desempatar. No modifiques
los contratos existentes para resolver el ejercicio.
