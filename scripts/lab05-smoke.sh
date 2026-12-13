#!/usr/bin/env bash
set -euo pipefail
base="${BASE_URL:-http://localhost:8080}"
for size in 0 1000 10000 100000; do
    expected=''
    for strategy in FOR STREAM SQL; do
        response="$(curl --fail-with-body -sS --max-time 30 "$base/api/lab05/reports?size=$size&strategy=$strategy")"
        result="$(jq -Sc '.result' <<< "$response")"
        if [[ "$strategy" == FOR ]]; then expected="$result"; else [[ "$result" == "$expected" ]]; fi
        jq -c '{strategy,size,elapsedNanos,total:.result.total,unique:.result.uniqueSales}' <<< "$response"
    done
done
echo 'PASS lab05: FOR/STREAM/SQL equivalent for every supported fixture size'
