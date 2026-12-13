# LAB 02 — Inventario concurrente

Estado inicial: pendiente.

## Dependencias
01. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
java-runtime-lab, quarkus-persistence, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
100 reservas de 1 unidad para stock 10. Versiones ingenua (barrera determinista), synchronized, ReentrantLock, CAS AtomicInteger, @Version con retry acotado en nueva transacción, PESSIMISTIC_WRITE, UPDATE condicional stock>=cantidad. Tabla aislada. Comparar JVM única con instancias múltiples. Thread, Runnable, Callable, ExecutorService, Future, CountDownLatch, volatile, JMM, locks y atomicidad. Exponer POST /api/lab02/run con límites y resultados observables.

## Criterios de aceptación
Variantes correctas: 10 éxitos, 90 rechazos, saldo 0; si retry agota, distinguir conflicto de stock insuficiente. Recoger todos Future, demostrar carrera y SQL real; comparar lockForUpdate y Cache::lock.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/02-inventory-concurrency.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
