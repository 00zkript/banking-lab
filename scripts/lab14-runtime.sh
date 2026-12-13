#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p target/lab14
log="target/lab14/runtime.jsonl"
app_pid=""
stop() {
    kill -TERM "$app_pid" 2>/dev/null || true
    for attempt in $(seq 1 30); do
        if ! kill -0 "$app_pid" 2>/dev/null; then break; fi
        sleep 1
    done
    if kill -0 "$app_pid" 2>/dev/null; then
        kill -KILL "$app_pid" 2>/dev/null || true
        wait "$app_pid" 2>/dev/null || true
        app_pid=""
        echo "FAIL: runtime exceeded shutdown deadline" >&2
        return 1
    fi
    set +e
    wait "$app_pid"
    status=$?
    set -e
    app_pid=""
    [[ "$status" == "0" || "$status" == "143" ]]
}
cleanup() { if [[ -n "$app_pid" ]]; then stop || true; fi; }
trap cleanup EXIT
for lab in 09 11 12 13; do bash "scripts/lab$lab-topics.sh"; done
QUARKUS_DATASOURCE_JDBC_URL="${LAB14_JDBC_URL:-jdbc:postgresql://localhost:5432/banking}" \
QUARKUS_DATASOURCE_USERNAME=banking QUARKUS_DATASOURCE_PASSWORD=banking_local \
KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
java -Dquarkus.http.host=127.0.0.1 -Dquarkus.http.port=8082 \
    -Dquarkus.rest-client.lab06-provider.url=http://localhost:8082 \
    -jar target/quarkus-app/quarkus-run.jar > "$log" 2>&1 &
app_pid=$!
started=false
for attempt in $(seq 1 60); do
    if ! kill -0 "$app_pid" 2>/dev/null; then echo "FAIL: runtime exited during startup; inspect $log" >&2; exit 1; fi
    if rg -q 'Profile prod activated' "$log" && curl -fsS --max-time 2 http://localhost:8082/q/health/live > /dev/null; then
        started=true
        break
    fi
    sleep 1
done
$started
BASE_URL=http://localhost:8082 bash scripts/lab14-smoke.sh --prod
stop
python3 - "$log" <<'PY'
import json
import sys
from uuid import UUID
raw = open(sys.argv[1]).read()
rows = [json.loads(line) for line in raw.splitlines() if line.startswith("{")]
assert "lab14-sensitive-fixture" not in raw, "Synthetic Authorization leaked to logs"
assert any("banking-lab stopped in" in row.get("message", "") for row in rows), "Shutdown incomplete"
assert not any(row.get("level") == "ERROR" for row in rows), "Runtime ERROR; inspect JSON log"
http = [row for row in rows if row.get("message") == "http_request_completed"]
assert len(http) == 6, "Missing HTTP log records"
for row in http:
    assert set(row["mdc"]) == {"correlationId", "httpMethod", "httpStatus"}
    UUID(row["mdc"]["correlationId"])
print("PASS packaged runtime: prod smoke, 6 JSON HTTP logs and complete shutdown without ERROR")
PY
