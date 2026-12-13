# Banking Lab — contrato de trabajo
Laboratorio educativo Java 21 imperativo, Quarkus, PostgreSQL y Kafka. No es software financiero productivo. Implementar SOLO la especificación solicitada, no todo el temario.

## Lectura obligatoria
- `docs/rules/ARCHITECTURE.md`, `CODING.md`, `BUSINESS.md`, `VERIFICATION.md` (en el mismo directorio).
- `specs/INDEX.md` y el spec seleccionado; `docs/PROGRESS.md` si existe.
- Usar las skills de `.agents/skills/` según el spec. Si no se cargan automáticamente, leer su SKILL.md directamente. Las reglas y el spec seleccionado prevalecen sobre el antiguo plan global. No ejecutar specs futuros.

## Flujo
1. Inspeccionar git status, POM, wrapper, fuentes y configuración; no borrar cambios del usuario. Registrar plan breve y dependencias.
2. Definir contratos, invariantes y límites transaccionales antes de codificar.
3. Implementar corte vertical funcional, después variantes didácticas aisladas.
4. Ejecutar pruebas y comandos de observación; recoger evidencia real y errores. No afirmar éxito sin ejecución.
5. Generar `docs/labs/NN-nombre.md`: problema, recorrido de archivos/métodos, código explicado, Java vs framework, equivalencias Laravel/NestJS, comandos, resultados, alternativas, preguntas con respuestas y ejercicio sin solución.
6. Actualizar `docs/PROGRESS.md`, indicando estado y bloqueos. Detenerse al terminar el spec solicitado.

No recrear el proyecto. Migrar com.namking a com.banking solo si corresponde; conservar dependencias externas. Java local con Maven Wrapper; infraestructura Compose ya suministrada. No duplicar brokers ni DB. No Jenkins. GitHub Actions exclusivamente. No introducir servicios cloud reales. No usar IA durante la evaluación supervisada.
