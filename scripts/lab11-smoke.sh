#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
id="$(cat /proc/sys/kernel/random/uuid)"
aggregate="$(cat /proc/sys/kernel/random/uuid)"
correlation="$(cat /proc/sys/kernel/random/uuid)"
now="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
body="$(jq -nc --arg id "$id" --arg aggregate "$aggregate" --arg correlation "$correlation" --arg now "$now" \
    '{eventId:$id,type:"OrderRecorded",version:1,aggregateId:$aggregate,amount:"5.00",currency:"PEN",occurredAt:$now,correlationId:$correlation}')"
for attempt in 1 2; do
    curl --fail-with-body -sS --max-time 10 -H 'Content-Type: text/plain' -H "X-Event-Key: $aggregate" \
        -d "$body" "$base/api/lab11/events" | jq -e '.partition==0 and .offset>=0'
done
curl --fail-with-body -sS --max-time 10 -H 'Content-Type: text/plain' -H 'X-Event-Key: invalid-fixture' \
    -d "invalid-json-$id" "$base/api/lab11/events" | jq -e '.offset>=0'
echo "PASS lab11 publish; eventId=$id (sent twice); inspect Inbox/effect and DLQ independently"
