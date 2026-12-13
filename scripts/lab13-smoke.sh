#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
base="${BASE_URL:-http://localhost:8080}"
run="$(cat /proc/sys/kernel/random/uuid)"
client="smoke-$run"
outage=false
if [[ "${1:-}" == "--outage" ]]; then outage=true; fi
restore=false
cleanup() { if $restore; then docker compose start kafka; fi; }
trap cleanup EXIT
open() {
    curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' \
        -d '{"owner":"Synthetic banking smoke"}' "$base/api/lab13/accounts" | jq -er '.id'
}
source="$(open)"
target="$(open)"
for operation in deposits withdrawals; do
    amount=100.00
    if [[ "$operation" == "withdrawals" ]]; then amount=10.00; fi
    curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' \
        -H "X-Client-Id: $client" -H "Idempotency-Key: $operation" \
        -d "$(jq -nc --arg amount "$amount" '{amount:$amount,currency:"PEN"}')" \
        "$base/api/lab13/accounts/$source/$operation" | jq -e '.operationId!=null and .eventId!=null'
done
if $outage; then restore=true; docker compose stop kafka; fi
payload="$(jq -nc --arg source "$source" --arg target "$target" \
    '{sourceId:$source,targetId:$target,amount:"25.00",currency:"PEN"}')"
first="$(curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' \
    -H "X-Client-Id: $client" -H 'Idempotency-Key: transfer' -d "$payload" "$base/api/lab13/transfers")"
second="$(curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' \
    -H "X-Client-Id: $client" -H 'Idempotency-Key: transfer' -d "$payload" "$base/api/lab13/transfers")"
[[ "$first" == "$second" ]]
event="$(jq -er '.eventId' <<< "$first")"
operation="$(jq -er '.operationId' <<< "$first")"
curl --fail-with-body -sS --max-time 10 "$base/api/lab13/accounts/$source" | jq -e '.balance==65.00'
curl --fail-with-body -sS --max-time 10 "$base/api/lab13/accounts/$target" | jq -e '.balance==25.00'
if $outage; then
    failed=false
    for attempt in $(seq 1 40); do
        state="$(curl --fail-with-body -sS --max-time 5 "$base/api/lab13/events/$event")"
        if jq -e '.state=="PENDING" and .attempts>=1 and .lastError=="KAFKA_SEND_FAILED_OR_UNCERTAIN"' <<< "$state" > /dev/null; then
            failed=true; echo "Broker stopped; transfer committed; Outbox: $state"; break
        fi
        sleep 1
    done
    $failed
    docker compose start kafka
    restore=false
fi
delivered=false
for attempt in $(seq 1 90); do
    state="$(curl -sS --max-time 5 "$base/api/lab13/events/$event/notification")"
    if jq -e '.state=="DELIVERED"' <<< "$state" > /dev/null; then delivered=true; echo "$state"; break; fi
    sleep 1
done
$delivered
curl --fail-with-body -sS --max-time 10 "$base/api/lab13/reports" | jq -e '.reconciled and .transferNet==0'
curl --fail-with-body -sS --max-time 10 "$base/api/lab13/accounts/$source/history?limit=100" | jq -e 'length==3'
docker compose exec -T postgres psql -U banking -d banking -c \
    "SELECT kind,amount FROM lab13_operations WHERE id='$operation'; SELECT account_id,delta,balance_after FROM lab13_movements WHERE operation_id='$operation'; SELECT state,attempts FROM lab13_outbox WHERE id='$event'; SELECT state,attempts FROM lab13_notifications WHERE event_id='$event'; SELECT count(*) AS provider_deliveries FROM lab13_provider_receipts WHERE event_id='$event';"
echo "PASS lab13 source=$source target=$target operation=$operation event=$event outage=$outage; balances65/25; replay same receipt"
