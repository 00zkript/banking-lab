#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
sku="SALE-$(cat /proc/sys/kernel/random/uuid)"
sku="${sku^^}"
body="$(jq -nc --arg sku "$sku" '{sku:$sku,name:"Synthetic sale fixture",description:"Lab03 snapshot",price:"10.50",stock:10}')"
product="$(curl --fail-with-body -sS --max-time 15 -H 'Content-Type: application/json' -d "$body" "$base/api/lab01/products" | jq -er .id)"
curl --fail-with-body -sS --max-time 15 -X POST "$base/api/lab03/products/$product/import" | jq -e '.stock == 10'
request="$(jq -nc --arg id "$product" '{lines:[{productId:$id,quantity:1},{productId:$id,quantity:2}]}')"
sale="$(curl --fail-with-body -sS --max-time 15 -H 'Content-Type: application/json' -d "$request" "$base/api/lab03/sales")"
echo "$sale" | jq -e '.total == 31.50 and (.lines|length) == 1 and .lines[0].quantity == 3'
id="$(jq -er .id <<< "$sale")"
curl --fail-with-body -sS --max-time 15 "$base/api/lab03/products/$product" | jq -e '.stock == 7'
curl --fail-with-body -sS --max-time 15 "$base/api/lab01/products/$product" | jq -e '.stock == 10'
for attempt in 1 2; do
    curl --fail-with-body -sS --max-time 15 -X POST "$base/api/lab03/sales/$id/cancel" | jq -e '.status == "CANCELLED"'
done
curl --fail-with-body -sS --max-time 15 "$base/api/lab03/products/$product" | jq -e '.stock == 10'
echo "PASS lab03: sale $id, product $product; synthetic history retained"
