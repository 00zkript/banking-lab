#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
base="${BASE_URL:-http://localhost:8080}"
id="$(cat /proc/sys/kernel/random/uuid)"
fixture="$(mktemp -d /tmp/banking-lab14-http.XXXXXXXX)"
cleanup() { rm -f "$fixture/headers" "$fixture/body" "$fixture/metrics" "$fixture/oversized"; rmdir "$fixture"; }
trap cleanup EXIT
curl --fail-with-body -sS --max-time 10 -D "$fixture/headers" -o "$fixture/body" \
    -H "X-Correlation-Id: $id" -H 'Authorization: Bearer lab14-sensitive-fixture' \
    "$base/api/lab14/fees?amount=100.50&plan=STANDARD"
jq -e '.fee==1.01 and .total==101.51 and .rounding=="HALF_UP"' "$fixture/body"
rg -iq "^X-Correlation-Id: $id" "$fixture/headers"
curl --fail-with-body -sS --max-time 10 "$base/api/lab14/fees?amount=100.50&plan=PREMIUM" | jq -e '.fee==0.25'
status="$(curl -sS --max-time 10 -o "$fixture/body" -w '%{http_code}' -H 'X-Correlation-Id: invalid' "$base/api/lab14/fees?amount=100")"
[[ "$status" == "400" ]]
jq -e '.code=="CORRELATION"' "$fixture/body"
status="$(curl -sS --max-time 10 -o "$fixture/body" -w '%{http_code}' "$base/api/lab14/fees?amount=invalid")"
[[ "$status" == "400" ]]
python3 -c 'print("x" * 70000, end="")' > "$fixture/oversized"
status="$(curl -sS --max-time 10 -o "$fixture/body" -w '%{http_code}' -H 'Content-Type: application/json' --data-binary @"$fixture/oversized" "$base/api/lab13/accounts")"
[[ "$status" == "413" ]]
curl --fail-with-body -sS --max-time 10 "$base/q/health/live" | jq -e '.status=="UP"'
ready=false
for attempt in $(seq 1 30); do
    status="$(curl -sS --max-time 5 -o "$fixture/body" -w '%{http_code}' "$base/q/health/ready")"
    if [[ "$status" == "200" ]]; then ready=true; break; fi
    sleep 1
done
$ready
jq -e '.status=="UP"' "$fixture/body"
curl --fail-with-body -sS --max-time 10 "$base/q/metrics" -o "$fixture/metrics"
rg -q '^banking_fee_quotes_total' "$fixture/metrics"
if [[ "${1:-}" == "--prod" ]]; then
    status="$(curl -sS --max-time 10 -o "$fixture/body" -w '%{http_code}' -H 'Content-Type: text/plain' \
        -H 'X-Event-Key: lab14-disabled-check' -d 'disabled-fixture' "$base/api/lab11/events")"
    [[ "$status" == "404" ]]
    status="$(curl -sS --max-time 10 -o "$fixture/body" -w '%{http_code}' -H 'Content-Type: application/json' \
        -d "$(jq -nc --arg id "$id" '{eventId:$id,delayMs:1500,failures:0}')" "$base/api/lab13/experiments/provider")"
    [[ "$status" == "404" ]]
fi
echo "PASS lab14 quotes/correlation/400/413/health/metrics; correlationId=$id prodGates=${1:-not-checked}"
