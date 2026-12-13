---
name: banking-architecture
description: Diseña o modifica límites de módulos, contratos REST, reglas monetarias y flujo transaccional.
---

# Procedimiento

Lee el spec seleccionado y el código existente. Define invariantes, contrato HTTP, dependencias y diagrama. Aplica la complejidad arquitectónica gradual de docs/rules/ARCHITECTURE.md. Usa puertos solo para límites reales; evita ciclos y sobreingeniería. Asegura que el caso de uso transaccional sea invocado por CDI, no mediante new. Registra decisión y pruebas esperadas. Revisa que no exista acceso de infraestructura desde dominio puro.

Sigue AGENTS.md, docs/rules/ y los criterios del spec seleccionado. No implementes mecanismos de labs futuros. Actualiza docs/PROGRESS.md con evidencia.
