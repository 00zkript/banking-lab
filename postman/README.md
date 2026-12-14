# Probar Banking Lab con Postman

Importa estos dos archivos con **Import → Files**:

- `Banking-Lab.postman_collection.json`: colección v2.1 con 86 solicitudes en 15 carpetas.
- `Banking-Lab-Local.postman_environment.json`: entorno con `baseUrl=http://localhost:8080`.

Selecciona **Banking Lab · Local** en el selector de entornos. Cambia `baseUrl` si
Quarkus usa otro puerto, por ejemplo `http://localhost:8082`; no agregues `/api`
ni una barra final. En Settings configura **Request timeout in ms: 45000**.
Los experimentos requieren el perfil dev, no el jar de producción.

## Preparación

Desde la raíz del proyecto, con Java 21 y Docker disponibles:

```bash
bash scripts/up.sh
bash scripts/lab09-topics.sh
bash scripts/lab11-topics.sh
bash scripts/lab12-topics.sh
bash scripts/lab13-topics.sh
./mvnw quarkus:dev -Ddebug=false
```

Reutiliza el Compose existente. Si la aplicación ya está iniciada y los topics
existen, basta con importar los archivos y seleccionar su puerto.

## Ejecutar

En la colección, selecciona **Run collection**, deja todas las solicitudes
seleccionadas, **1 iteración** y ejecución secuencial. También puedes ejecutar
una carpeta completa. Cada carpeta que necesita productos o cuentas crea sus
propios fixtures; no depende de haber ejecutado otro lab antes.

Para pruebas manuales con **Send**, sigue las solicitudes numeradas de cada carpeta.
Los scripts de respuesta guardan IDs, referencias de replay y contadores en las
**variables de colección**. Deja esos valores administrados automáticamente;
el entorno solo contiene `baseUrl`, para evitar ocultar los IDs con valores vacíos.
Al repetir una carpeta completa, se generan UUID nuevos y no colisionan sus datos.
Para repetir el flujo, comienza desde la primera solicitud; reenviar solo una venta
o una apertura de cuenta crea otra operación según el contrato de esa API.

Los tests verifican códigos HTTP, stock, totales, saldos, deduplicación de respuestas
y reconciliación según cada caso. Los **400/404/409/503 esperados** son parte de las
pruebas: un test verde indica que se obtuvo el error previsto.

| Carpeta | Qué probar |
|---|---|
| 00 | OpenAPI, Swagger UI y ausencia del starter `/hello` |
| 01 | Crear/leer/modificar/buscar/desactivar; SKU repetido y validación |
| 02 | Siete variantes de inventario; NAIVE reproduce una carrera incorrecta |
| 03 | Snapshot, venta consolidada, stock aislado, cancelación repetida |
| 04 | Checkout, replay exacto, conflicto de payload y un solo descuento |
| 05 | Igualdad de resultados FOR/STREAM/SQL y fixture vacío |
| 06 | Proveedor local, Futures, CompletableFuture, primera válida y deadline |
| 07 | Cinco estrategias de hilos, límite de concurrencia y fallos simulados |
| 08 | Carpeta informativa: diagnóstico de memoria por consola |
| 09 | Pedidos SYNC y KAFKA; ack del broker |
| 10 | Carpeta informativa: particiones por consola |
| 11 | Evento duplicado, mensaje inválido para DLQ y replay auditado |
| 12 | Venta y Outbox; consultar hasta SENT |
| 13 | Depósito100/retiro10/transferencia25, replay, saldos65/25, historial, notificación |
| 14 | Comisiones, errores, health y métricas |

### Resultados asíncronos

Las consultas de estado de las carpetas 12 y 13 se repiten con
`pm.execution.setNextRequest` en Collection Runner/Newman: máximo 30 consultas con
500 ms entre intentos, además del tiempo HTTP. Si no alcanzan `SENT` o `DELIVERED`,
el test final falla. Una notificación todavía no creada puede devolver 404 mientras
se espera su aceptación; el resultado final debe ser 200 con estado DELIVERED.

Con **Send**, Postman no encadena solicitudes automáticamente: repite manualmente
la consulta de estado. Un intento intermedio no certifica el resultado final.
El contador vuelve a cero al crear la venta/transferencia y al terminar el seguimiento.

El HTTP 202 del lab09/11 confirma publicación, no ejecución de todos los consumidores.
Comprueba Inbox/efectos/DLQ con los comandos SQL y Kafka de las guías
[09](../docs/labs/09-kafka-orders.md), [11](../docs/labs/11-kafka-reliability.md)
y [12](../docs/labs/12-outbox.md). La colección no detiene Kafka ni elimina datos;
conserva los fixtures sintéticos y el historial en la base dev.

### Laboratorios por consola

El Lab 0 de algoritmos, Lab08 y Lab10 no exponen endpoints HTTP:

```bash
./mvnw -B -Dtest=AlgorithmsTest test
java -cp target/classes com.banking.lab00.AlgorithmsDemo
bash scripts/lab08-memory.sh
bash scripts/lab10-partitions.sh
```

## Newman opcional

Si tienes Newman instalado, desde la raíz:

```bash
newman run postman/Banking-Lab.postman_collection.json \
  -e postman/Banking-Lab-Local.postman_environment.json \
  --timeout-request 45000 --timeout-script 5000
```

Para otro puerto agrega `--env-var baseUrl=http://localhost:8082`.
No requiere tokens ni credenciales de servicios externos.

## Verificación de esta entrega

Formato validado contra el esquema oficial Postman Collection v2.1. Rutas y métodos
contrastados con el documento OpenAPI JSON obtenido de la API local. La evidencia
de ejecución y sus límites se registran en [PROGRESS](../docs/PROGRESS.md).

Ejecución final contra `http://localhost:8080` el 2026-12-13 con Newman 6.2.3:
**PASS: 1 iteración, 91 requests HTTP (incluye reintentos), 164 assertions, 0 fallos**.
Los 93 scripts de la colección también pasaron validación de sintaxis JavaScript.
No se ejecutó la interfaz gráfica de Postman ni la suite Maven en esta entrega.
La primera ejecución reveló SKU sin mayúsculas y Accept duplicado en métricas;
ambos problemas se corrigieron y se repitió la colección completa hasta pasar.
Logs locales: `/tmp/banking-postman-run.log` y `/tmp/banking-postman-run.json`.
No se modificaron contratos Java, POM, configuración ni infraestructura.
