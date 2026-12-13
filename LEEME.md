# Instalación y uso — Banking Lab v2
No borres el proyecto. Conserva pom.xml, mvnw, .mvn, src, .git y código propio. Guarda cambios con Git o copia local. Extrae este ZIP en una carpeta temporal, compara y sustituye deliberadamente los archivos del kit anterior (AGENTS.md, skills, instrucciones). Los viejos PROMPT.md, docs/LAB-SPEC.md y docs/ACCEPTANCE.md pueden archivarse fuera del repositorio si pertenecían exclusivamente al kit anterior. No borrar documentación propia. Si ya tienes compose.yaml, compara puertos, credenciales, volúmenes y servicios; conserva uno solo. No uses docker compose down -v en tu máquina: elimina datos. El workflow CI sí puede eliminar sus volúmenes efímeros.

## Arranque
Desde la raíz del proyecto, después de copiar los archivos del kit:
```bash
bash scripts/up.sh
```
Requiere Docker Compose v2 con --wait y puertos 5432/9092 libres. PostgreSQL 16.6 y Kafka 4.0.2 (KRaft, broker único) con volúmenes persistentes; claves ficticias locales. Kafka no crea topics automáticamente: cada spec Kafka debe suministrar script de creación explícita. El broker local anuncia localhost:9092 al host y kafka:29092 dentro de Compose. No es configuración de producción. Si el volumen PostgreSQL existente tiene otro usuario/contraseña, ajustar configuración sin eliminar datos.

## Codex
Inicia una sesión nueva en la raíz tras copiar skills. Enviar:
```
Lee AGENTS.md y ejecuta exclusivamente specs/00-bootstrap.md. Usa las skills pertinentes, verifica la infraestructura Compose existente y detente al cumplir los criterios. No implementes otros labs.
```
Después, sustituir la ruta por el spec deseado. Consultar specs/INDEX.md. Ejemplo:
```
Implementa exclusivamente specs/02-inventory-concurrency.md siguiendo AGENTS.md, las reglas compartidas y las skills indicadas. Verifica dependencias, ejecuta pruebas, documenta evidencia y detente.
```

## Infraestructura y tests
Java corre localmente con ./mvnw quarkus:dev tras bootstrap. Swagger /q/swagger-ui. DB banking para dev, banking_test para tests. scripts/up.sh asegura que exista la DB de pruebas. Para Kafka, los specs deben crear topics/grupos de test independientes, limpiarlos con cuidado y usar bootstrap localhost:9092. No levantar Dev Services adicionales. Detener con docker compose stop, reiniciar con bash scripts/up.sh. GitHub Actions ya tiene plantilla de workflow; Codex debe verificarla junto al proyecto real. No Jenkins.

## Alcance
Este paquete contiene especificaciones e infraestructura, no implementación Java. Compose y CI deben probarse en tu entorno; no son certificados de ejecución. Las versiones son seleccionadas para el laboratorio, no para reproducir BCP. Documentación educativa en español y código inglés.
