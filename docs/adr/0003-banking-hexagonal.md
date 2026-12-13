# ADR0003 — Monolito bancario hexagonal con efectos asíncronos

Fecha:2026-12-13. Estado:aceptada para spec13.

Contexto: integrar concurrencia, transacciones, idempotencia y eventos sin heredar tablas
mutables de las demos previas ni introducir microservicios. Dominio sin dependencias JPA,
REST o CDI; capa de aplicación delimita casos de uso y transacciones.

Decisión: features ledger, events y notifications bajo com.banking.lab13. Ledger tiene
dominio puro, puerto Ledger/BankEvents y adaptadores PostgreSQL/Panache y REST. Events
coordina PublicationQueue y EventPublisher, implementados por SQL y Kafka. Notifications
coordina NotificationQueue y NotificationProvider, implementados por SQL y simulador local.
Se reutilizan solo IntegrationEvent/EventCodec/KafkaGateway y errores compartidos estables.

Cuentas nuevas con saldo0 PEN; depósitos/retiros representan entradas/salidas simuladas,
no pagos externos. Money positivo escala2 y máximo12 enteros; balances hasta20 enteros.
Transferencia requiere cuentas distintas y locks UUID en orden antes del débito/crédito.
Claim idempotente por cliente+tipo+clave, hash canónico y Receipt persistido en la misma
transacción que saldos, operación, movimientos y Outbox. Claves se conservan sin TTL.
Crear una cuenta no es idempotente porque no mueve dinero; no hay saldo inicial oculto.

Outbox propio usa SKIP LOCKED, lease15s y fencing por token; ack real fuera de SQL,
estado SENT condicionado por dueño vigente. Inbox y trabajo de notificación se confirman
juntos; el consumidor no llama al proveedor ni participa en la transacción del dinero.
Otro dispatcher reclama notificaciones, llama al puerto fuera de SQL y confirma DELIVERED.
Reintentos durables1..60s en ambos flujos y hasta5 trabajos por tick1s.

Proveedor local síncrono con Timeout500ms, hasta2 retries, CircuitBreaker6 intentos/50%
con reapertura de prueba tras1s y Bulkhead2. Recibo independiente por eventId modela un
proveedor que soporta idempotencia; su propio commit REQUIRES_NEW no comparte atomicidad
con DELIVERED. Los fallos de fixture solo están disponibles en dev/test y limitados.
Se agrega solo la extensión smallrye-fault-tolerance del BOM existente.

Consecuencias: Receipt replay conserva saldos históricos; GET cuenta devuelve el saldo
actual. No se promete exactly-once de red, orden por cuenta en Kafka ni cancelación remota
por Timeout. No se modifica dinero para compensar una notificación fallida. Este registro
de movimientos es un ledger simplificado: transferencias tienen dos piernas balanceadas,
depósitos/retiros no registran una cuenta contable externa. No hay libro mayor completo,
intereses, conciliación bancaria externa, liquidación, autenticación ni Saga distribuida.
No se implementa spec14 ni se crean servicios cloud, brokers o bases adicionales.
