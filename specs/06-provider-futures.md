# LAB 06 — Cotizaciones logísticas concurrentes

Estado inicial: pendiente.

## Dependencias
00. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
java-runtime-lab, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Cinco proveedores HTTP simulados con latencia/error configurable, REST Client real. Secuencial vs pool acotado/Future vs CompletableFuture; resultado parcial, primera válida, timeout global y por llamada. supplyAsync, thenApply/Compose/Combine, allOf/anyOf (no confundir primera completada con primera válida), handle, exceptionally, orTimeout, cancelación, cierre. No common pool para I/O bloqueante.

## Criterios de aceptación
Pruebas con éxito parcial, timeout y fallo total; medir timeline y threads; evitar pool por request, evitar bloquear event loop; explicar timeout no cancela necesariamente I/O; comparar Promise.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/06-provider-futures.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
