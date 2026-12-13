# LAB 08 — Caché de productos y memoria

Estado inicial: pendiente.

## Dependencias
00. Verificar antes de implementar. Si faltan, informar y no implementar labs futuros automáticamente.

## Skills
java-runtime-lab, banking-verification, learning-guide. Leer instrucciones compartidas de AGENTS.md.

## Requerimiento funcional y técnico
Procesos Java aislados: objetos temporales, caché sin límite, caché limitada Caffeine, ThreadLocal retenido. Heap limitado -Xms/-Xmx, -Xlog:gc*, G1/ZGC Java 21; jcmd heap_info/class_histogram/Thread.print/heap_dump, jstat, JFR. Heap/stack/metaspace/GC roots, referencias, generaciones, STW, JIT, escape analysis.

## Criterios de aceptación
Scripts con timeout y memoria límite; evidencia GC y retención, comparar caché acotada; OOM solo proceso hijo; no dumps sensibles; explicar diagnóstico producción.

## Entregables
Código ejecutable, pruebas, comandos reproducibles, documentación `docs/labs/08-jvm-memory.md`, actualización de PROGRESS.md. Especificar endpoints, payloads, archivos y métodos reales; resultados esperados y observados por separado. No alterar otros labs salvo utilidades compartidas justificadas. Finalizar al verificar este spec.
