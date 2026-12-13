# Azure Functions y APIM — ejemplo separado, sin recursos reales

Estos archivos son material de estudio del spec14. No se añadieron SDKs Azure al POM,
no se ejecutó az/func, no se crearon suscripciones ni recursos y no hay credenciales cloud.

`FeeFunction.java.example` ilustra un adaptador HTTP Java que reutilizaría Money y las
estrategias puras del lab14 en un proyecto Azure Functions separado. El worker de Functions
no es CDI Quarkus: no basta copiar @ApplicationScoped o @Transactional y esperar el mismo
interceptor. Requeriría empaquetar el dominio y configurar el SDK/runtime de ese proyecto.
El archivo no se compila ni se despliega en el build principal; no se afirma que se probó
la integración Functions. Su función es una consulta sin escrituras.

AuthorizationLevel.FUNCTION exige una clave de función, no identifica por sí sola al titular
de una cuenta. Referencia del
[trigger HTTP Java](https://learn.microsoft.com/en-us/azure/azure-functions/functions-bindings-http-webhook-trigger?pivots=programming-language-java&tabs=in-process%2Cfunctionsv2).
En un diseño real se comprobarían identidad y autorización también en el backend, evitando
que pueda saltarse APIM y acceder con un ID ajeno. No se implementa ese despliegue aquí.

`apim-policy.xml` es una plantilla con validación Bearer JWT, audiencia y rol Fees.Reader,
rate-limit por subject y correlation ID asignado por el gateway. Named values
`openid-config-url` y `banking-audience` deben configurarse aparte; `backend.invalid`
es intencionalmente un destino no operativo. Sintaxis basada en
[validate-jwt de Microsoft](https://learn.microsoft.com/en-us/azure/api-management/validate-jwt-policy).
La comprobación local solo valida XML bien formado; no ejecuta el motor de expresiones APIM
ni confirma semántica de despliegue. No se guardan tokens ni claves en XML.

Secuencia conceptual: cliente autenticado → APIM valida JWT/rol/cuota → función de cotización
sin estado → respuesta. Para comandos financieros harían falta controles de propiedad de
cuenta, idempotencia durable, timeouts acotados y protección del backend; reintentar una
mutación desde el gateway sin contrato de idempotencia puede duplicar efectos.
