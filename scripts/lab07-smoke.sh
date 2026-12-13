#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
for mode in SEQUENTIAL POOL_10 POOL_50 VIRTUAL VIRTUAL_LIMITED; do
    body="$(jq -nc --arg mode "$mode" '{mode:$mode,workload:"IO",tasks:1000,delayMs:1,limit:20,failEvery:0}')"
    result="$(curl --fail-with-body -sS --max-time 25 -H 'Content-Type: application/json' -d "$body" "$base/api/lab07/run")"
    jq -e '.completed==1000 and .successes==1000 and .errors==0 and .checksum==500500 and .requestVirtual' <<< "$result"
    if [[ "$mode" == VIRTUAL_LIMITED ]]; then jq -e '.maximumConcurrency<=20' <<< "$result"; fi
    echo "$result"
done
curl --fail-with-body -sS --max-time 25 -H 'Content-Type: application/json' \
    -d '{"mode":"VIRTUAL_LIMITED","workload":"CPU","tasks":1000,"delayMs":0,"limit":20,"failEvery":10}' \
    "$base/api/lab07/run" | jq -e '.completed==1000 and .successes==900 and .errors==100'
echo 'PASS lab07: bounded shipment experiments'
