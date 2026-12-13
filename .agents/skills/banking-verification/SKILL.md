---
name: banking-verification
description: Ejecuta pruebas y revisión de calidad para los escenarios bancarios, concurrencia e integración.
---

# Procedimiento

Lee los criterios de aceptación del spec seleccionado. Ejecuta primero tests puros, luego integración y smoke HTTP con infraestructura disponible. Usa fixtures aisladas, barriers/latches y Future.get con timeout; no ocultar errores. Comprueba invariantes, unicidad, fallos antes/después del commit, ack y recuperación. Verifica scripts y arranque desde README. Anota comando y resultado PASS/FAIL/NOT RUN en PROGRESS. No desactivar pruebas ni confundir mocks con broker/DB real.

Sigue AGENTS.md, docs/rules/ y los criterios del spec seleccionado. No implementes mecanismos de labs futuros. Actualiza docs/PROGRESS.md con evidencia.
