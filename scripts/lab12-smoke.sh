#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
base="${BASE_URL:-http://localhost:8080}"
outage=false
if [[ "${1:-}" == "--outage" ]]; then outage=true; fi
restore=false
cleanup() {
    if $restore; then docker compose start kafka; fi
}
trap cleanup EXIT
sku="OUTBOX-$(cat /proc/sys/kernel/random/uuid)"
product="$(curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' \
    -d "$(jq -nc --arg sku "${sku^^}" '{sku:$sku,name:"Outbox smoke fixture",price:"10.50",stock:10}')" \
    "$base/api/lab01/products" | jq -er '.id')"
curl --fail-with-body -sS --max-time 10 -X POST "$base/api/lab12/products/$product/import" | jq -e '.stock==10'
if $outage; then
    restore=true
    docker compose stop kafka
fi
result="$(curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' \
    -d "$(jq -nc --arg product "$product" '{lines:[{productId:$product,quantity:3}]}')" "$base/api/lab12/sales")"
echo "$result" | jq -e '.sale.total==31.50 and (.sale.lines|length)==1'
event="$(jq -er '.eventId' <<< "$result")"
sale="$(jq -er '.sale.id' <<< "$result")"
curl --fail-with-body -sS --max-time 10 "$base/api/lab12/products/$product" | jq -e '.stock==7'
if $outage; then
    failed=false
    for attempt in $(seq 1 25); do
        state="$(curl --fail-with-body -sS --max-time 5 "$base/api/lab12/outbox/$event")"
        if jq -e '.state=="PENDING" and .attempts>=1 and .lastError=="KAFKA_SEND_FAILED_OR_UNCERTAIN"' <<< "$state" > /dev/null; then
            failed=true
            echo "Broker stopped; sale confirmed; pending Outbox: $state"
            break
        fi
        sleep 1
    done
    $failed
    docker compose start kafka
    restore=false
fi
sent=false
for attempt in $(seq 1 90); do
    state="$(curl --fail-with-body -sS --max-time 5 "$base/api/lab12/outbox/$event")"
    if jq -e '.state=="SENT" and .sentAt!=null' <<< "$state" > /dev/null; then
        sent=true
        echo "$state"
        break
    fi
    sleep 1
done
$sent
effect=false
for attempt in $(seq 1 30); do
    count="$(docker compose exec -T postgres psql -U banking -d banking -Atc \
        "SELECT count(*) FROM lab12_effects WHERE event_id='$event'")"
    if [[ "$count" == "1" ]]; then effect=true; break; fi
    sleep 1
done
$effect
docker compose exec -T postgres psql -U banking -d banking -c \
    "SELECT id,state,attempts,last_error FROM lab12_outbox WHERE id='$event'; SELECT event_id,sale_id,amount FROM lab12_effects WHERE event_id='$event'; SELECT stock FROM lab12_products WHERE id='$product';"
echo "PASS lab12 sale=$sale event=$event product=$product outage=$outage; one local effect"
