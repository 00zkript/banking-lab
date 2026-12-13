#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
for variant in SYNCHRONIZED LOCK CAS OPTIMISTIC PESSIMISTIC CONDITIONAL; do
    response="$(curl --fail-with-body -sS --max-time 40 -H 'Content-Type: application/json' \
        -d "{\"variant\":\"$variant\",\"attempts\":100,\"initialStock\":10,\"quantity\":1,\"maxRetries\":20}" \
        "$base/api/lab02/run")"
    echo "$response" | jq -e '.successes == 10 and .insufficientStock == 90 and .conflicts == 0 and .remainingStock == 0'
    echo "$response"
done
# Deliberately unsafe variant is available only in dev/test.
curl --fail-with-body -sS --max-time 40 -H 'Content-Type: application/json' \
    -d '{"variant":"NAIVE","attempts":100,"initialStock":10,"quantity":1,"maxRetries":20}' \
    "$base/api/lab02/run" | jq -e '.successes == 100 and .remainingStock == 9'
echo 'PASS lab02 smoke; isolated run rows retained for SQL inspection'
