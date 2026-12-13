# LAB 07 — Consultas masivas de envíos

Estado inicial: pendiente.

## Dependencias
06. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
java-runtime-lab, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
1.000 I/O simuladas acotadas: secuencial, pool 10/50, virtual thread por tarea, virtual + Semaphore. CPU-bound contraste. Thread.ofVirtual/isVirtual, carrier, scheduler, ThreadLocal, pinning Java 21, @RunOnVirtualThread cuando compatible. Medir duración, throughput, máxima concurrencia, errores.

## Criterios de aceptación
Mismo número de resultados, máximo concurrencia <= límite, tareas terminan y Future comprobados; varias mediciones, explicar límites JDBC y proveedor, no benchmark formal; endpoint dev limitado.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/07-virtual-threads.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
