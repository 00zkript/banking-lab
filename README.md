# Banking Lab

Laboratorio educativo con Java 21, Quarkus, PostgreSQL y Kafka. Alcance implementado: spec 00, entorno base.

Desde la raíz, con Java 21 y Docker Compose disponibles:

```bash
java -version
./mvnw -version
bash scripts/up.sh
./mvnw test
./mvnw verify
./mvnw quarkus:dev
```

Swagger UI: <http://localhost:8080/q/swagger-ui/>. OpenAPI: <http://localhost:8080/q/openapi>.
El bootstrap no expone endpoints de negocio; `/hello` fue retirado.

Java se ejecuta localmente; Compose suministra un PostgreSQL y un Kafka KRaft.
Dev usa `banking`; tests usan `banking_test`. Las credenciales ficticias están en la configuración local.
Kafka todavía no está integrado en Java. No hay entidades ni migraciones de negocio.

Para detener infraestructura conservando datos: `docker compose stop`.
No eliminar volúmenes locales. El perfil de producción requiere configuración externa de datasource;
el bootstrap configura exclusivamente dev y test.

Consultar [guía del bootstrap](docs/labs/00-bootstrap.md), [resultados](docs/PROGRESS.md)
y [especificaciones](specs/INDEX.md). Ejecutar un spec por vez.
