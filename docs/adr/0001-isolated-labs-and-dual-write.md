# ADR0001 — Aislamiento de labs y dual write didáctico

Fecha:2026-12-13. Estado:aceptada para specs01–11.

Contexto: cada experimento debe poder observarse sin modificar resultados anteriores.
Catálogo, inventario de concurrencia y ventas tienen responsabilidades y fallos distintos.

Decisión: lab01 conserva catálogo; lab02 usa filas UUID propias; lab03 importa una instantánea
única a tablas propias y no actualiza el catálogo. lab04 continúa explícitamente sobre lab03
para confirmar claim, venta, pago simulado y respuesta juntos. lab05 usa fixture/CTE sin escrituras.
No se duplican PostgreSQL ni Kafka.

En lab09, pedido SQL y publicación son escrituras separadas deliberadas. Ack del productor no
representa consumo ni atomicidad entre Kafka/DB. No se añade Outbox/Inbox anticipadamente:
las garantías de esos specs siguen pendientes hasta implementarlas y verificarlas.

Lab11 agrega Inbox y efecto local atómicos en tablas propias. Usa un consumidor Kafka manual
para mostrar el offset confirmado con commitSync tras el retorno transaccional CDI, mientras
lab09 conserva SmallRye y su configuración original. El reinicio cierra y recrea el cliente;
no simula una caída de toda la JVM. La publicación de replay y su auditoría siguen siendo
dos escrituras separadas. Outbox permanece pendiente del spec12.

Consecuencias: hay snapshots que no se sincronizan automáticamente; las guías lo hacen explícito.
Los tests usan banking_test y topics/grupos UUID; dev usa los nombres documentados y conserva
fixtures sintéticas. Las transacciones de servicio REQUIRED pueden componerse: timeout común
configurado al entrar, no redefinido por un método anidado.
