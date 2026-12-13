#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
customer="$(cat /proc/sys/kernel/random/uuid)"
for mode in SYNC KAFKA; do
    body="$(jq -nc --arg id "$customer" '{customerId:$id,amount:"50.00"}')"
    reply="$(curl --fail-with-body -sS --max-time 10 -w '\n%{time_total}' -H 'Content-Type: application/json' \
        -d "$body" "$base/api/lab09/orders?mode=$mode")"
    seconds="${reply##*$'\n'}"
    event="${reply%$'\n'*}"
    jq -e '.version==1 and .type=="OrderCreated" and .amount==50 and .eventId!=null and .correlationId!=null' <<< "$event"
    echo "$mode ${seconds}s $event"
done
echo 'PASS lab09 HTTP; inspect Kafka groups and lab09_effects to observe asynchronous completion'
