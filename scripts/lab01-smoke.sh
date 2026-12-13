#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}/api/lab01/products"
sku="SMOKE-$(cat /proc/sys/kernel/random/uuid)"
sku="${sku^^}"
body="$(jq -nc --arg sku "$sku" '{sku:$sku,name:"Smoke laptop",description:"Synthetic dev fixture",price:"100.50",stock:10}')"
created="$(curl --fail-with-body -sS --max-time 15 -H 'Content-Type: application/json' -d "$body" "$base")"
id="$(jq -er '.id' <<< "$created")"
echo "$created" | jq -e '.currency == "PEN" and .stock == 10'
curl --fail-with-body -sS --max-time 15 "$base/$id" | jq -e --arg sku "$sku" '.sku == $sku'
curl --fail-with-body -sS --max-time 15 -X PATCH -H 'Content-Type: application/json' \
    -d '{"price":"101.25","stock":9}' "$base/$id" | jq -e '.price == 101.25 and .stock == 9'
curl --fail-with-body -sS --max-time 15 "$base?name=Smoke&status=ACTIVE&minPrice=101&maxPrice=102&size=10" | jq -e '.total >= 1'
curl --fail-with-body -sS --max-time 15 -X POST "$base/$id/deactivate" | jq -e '.status == "INACTIVE"'
echo "PASS lab01 smoke: $id ($sku); synthetic fixture retained inactive in dev"
