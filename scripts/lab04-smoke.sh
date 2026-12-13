#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
suffix="$(cat /proc/sys/kernel/random/uuid)"
sku="IDEM-${suffix^^}"
body="$(jq -nc --arg sku "$sku" '{sku:$sku,name:"Synthetic checkout",price:"10.50",stock:10}')"
product="$(curl --fail-with-body -sS --max-time 15 -H 'Content-Type: application/json' -d "$body" "$base/api/lab01/products" | jq -er .id)"
curl --fail-with-body -sS --max-time 15 -X POST "$base/api/lab03/products/$product/import" | jq -e '.stock == 10'
request="$(jq -nc --arg id "$product" '{lines:[{productId:$id,quantity:2}]}')"
client="smoke-$suffix"
first="$(curl --fail-with-body -sS --max-time 15 -H 'Content-Type: application/json' -H "X-Client-Id: $client" -H 'Idempotency-Key: checkout-1' -d "$request" "$base/api/lab04/sales")"
replay="$(curl --fail-with-body -sS --max-time 15 -H 'Content-Type: application/json' -H "X-Client-Id: $client" -H 'Idempotency-Key: checkout-1' -d "$request" "$base/api/lab04/sales")"
[[ "$first" == "$replay" ]]
echo "$first" | jq -e '.sale.total == 21 and .paymentId != null'
changed="$(jq -nc --arg id "$product" '{lines:[{productId:$id,quantity:3}]}')"
status="$(curl -sS --max-time 15 -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -H "X-Client-Id: $client" -H 'Idempotency-Key: checkout-1' -d "$changed" "$base/api/lab04/sales")"
[[ "$status" == '409' ]]
curl --fail-with-body -sS --max-time 15 "$base/api/lab03/products/$product" | jq -e '.stock == 8'
echo "$first"
echo "PASS lab04: client $client; persisted sale/payment/response retained in dev"
