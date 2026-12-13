# LAB 0 — Pruebas técnicas, búsquedas y ordenamientos

Ampliación solicitada por el usuario. Complementa `00-bootstrap.md`, sin sustituirlo.

## Dependencias y plan

Java 21 y Maven Wrapper existentes; JUnit ya incluido. Sin dependencias de otros labs,
DB, Kafka, endpoints ni transacciones. Inspeccionar estado y reglas; definir contratos;
implementar funciones puras y demo; probar casos límite y oráculos independientes;
documentar soluciones y evidencia. No modificar contratos de labs anteriores.

## Skills

learning-guide, java-runtime-lab y banking-verification.

## Alcance y contratos

Package `com.banking.lab00`. Seis problemas resueltos: Two Sum, palíndromo, anagramas,
frecuencias (for y Stream), delimitadores balanceados y suma máxima de subarreglo.
Búsqueda lineal y binaria; ordenamientos burbuja, selección, inserción, merge y quick.

- Entradas null se rechazan con NullPointerException. Vacío es válido.
- Búsquedas devuelven primer índice o -1; binaria exige orden ascendente previo.
- Ordenamientos devuelven copia ascendente con la misma multiplicidad de elementos.
- Ninguna función modifica sus entradas ni mantiene estado entre llamadas.
- Two Sum devuelve Optional con índices distintos; suma y objetivo en long.
- Suma máxima usa long y OptionalLong para vacío; subarreglo no vacío en los demás casos.
- Strings se comparan exactamente por code points, sin normalizar mayúsculas ni Unicode.
- Delimitadores acepta únicamente ()[]{}; vacío balanceado, otros símbolos inválidos.

## Criterios de aceptación y entregables

Soluciones Java imperativas ejecutables; demo con fixtures acotadas; pruebas JUnit de
casos positivos, negativos, vacíos, duplicados, extremos enteros y Unicode. Comparar
ordenamientos con Arrays.sort, búsquedas entre sí y suma máxima/Two Sum con fuerza bruta
sobre fixtures deterministas. Comparar frecuencias for/Stream. Explicar invariantes,
complejidad, trazas y elecciones; sin presentar tiempos como benchmarks.

Guía `docs/labs/00-algorithms.md`, enlaces README/INDEX y actualización PROGRESS.
Registrar comandos exactos y resultados ejecutados; integración DB/HTTP/Kafka no aplica.
Detenerse al completar esta ampliación.
