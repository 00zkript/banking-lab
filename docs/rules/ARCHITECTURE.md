# Arquitectura compartida
- Maven estándar: src/main/java, src/main/resources, src/test/java. Package by lab: com.banking.lab01, lab02...; shared solo para componentes estables sin dependencia hacia labs.
- Labs 01–04: capas resource/service/repository/entity/dto según necesidad. No forzar puertos para CRUD. Labs 05–08: Java puro donde sea posible; adaptador REST opcional. Labs 09–12: módulo pedidos/ventas con adaptadores Kafka y persistencia. Lab 13: hexagonal por feature, dominio puro, puertos y adaptadores.
- Cada lab tiene rutas /api/labNN, tablas prefijadas labNN_ y topics labNN.* (salvo continuidad explícita, documentada). No modificar resultados anteriores ni compartir tablas mutables entre demos. Reutilizar utilidades, no duplicar infraestructura.
- Flyway: versiones globalmente únicas y crecientes, nunca editar migraciones aplicadas. DTO separado de entidad JPA; repositorio Panache imperativo. Transacciones en servicios/casos de uso. No compartir EntityManager o entidades gestionadas entre hilos.
- Docker Compose: un PostgreSQL y un Kafka KRaft; UI no obligatoria. Java local. Tests usan DB separada banking_test y topics/grupos exclusivos de ejecución; evitar datos del entorno dev. Desactivar Dev Services para DB y Kafka cuando se usa Compose.
- Ejemplos defectuosos solo en tests/programas aislados o endpoints explícitamente habilitados en dev; no exponer en producción. Límites de carga, espera y memoria.
- No microservicios artificiales; diagramas Mermaid, README y ADR breve cuando exista una decisión significativa.
