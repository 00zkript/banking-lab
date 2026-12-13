#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
providers='[{"name":"ALPHA","delayMs":10,"fail":false},{"name":"BRAVO","delayMs":10,"fail":false},{"name":"CHARLIE","delayMs":10,"fail":false},{"name":"DELTA","delayMs":10,"fail":false},{"name":"ECHO","delayMs":10,"fail":false}]'
for mode in SEQUENTIAL FUTURE COMPLETABLE; do
    body="$(jq -nc --arg mode "$mode" --argjson providers "$providers" '{mode:$mode,globalTimeoutMs:3000,providers:$providers}')"
    response="$(curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' -d "$body" "$base/api/lab06/quotes")"
    jq -e '(.results|map(select(.status=="SUCCESS"))|length)==5' <<< "$response"
    echo "$response"
done
first="$(jq -nc --argjson providers "$providers" '{mode:"FIRST_VALID",globalTimeoutMs:3000,providers:($providers|map(.fail=(.name!="BRAVO")))}')"
curl --fail-with-body -sS --max-time 10 -H 'Content-Type: application/json' -d "$first" "$base/api/lab06/quotes" | jq -e '.selectedProvider=="BRAVO"'
timeout="$(jq -nc --argjson providers "$providers" '{mode:"FUTURE",globalTimeoutMs:20,providers:($providers|map(.delayMs=1000))}')"
reply="$(curl -sS --max-time 10 -w '|%{http_code}' -H 'Content-Type: application/json' -d "$timeout" "$base/api/lab06/quotes")"
[[ "${reply##*|}" == 503 ]]
jq -e '.bestPrice==null' <<< "${reply%|*}"
echo 'PASS lab06: real HTTP client, three strategies, first valid and global timeout'
