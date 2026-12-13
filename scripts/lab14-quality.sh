#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash scripts/lab14-secrets.sh
fixture="$(mktemp -d /tmp/banking-lab14-secret.XXXXXXXX)"
cleanup() { rm -f "$fixture/token.txt" "$fixture/result.log"; rmdir "$fixture"; }
trap cleanup EXIT
# Deliberately synthetic and never sent to a provider; do not commit token-shaped fixtures.
printf 'AKIA%016d\n' 0 > "$fixture/token.txt"
set +e
bash scripts/lab14-secrets.sh "$fixture" > "$fixture/result.log" 2>&1
status=$?
set -e
if (( status != 1 )); then echo "FAIL: synthetic secret must be rejected with exit 1" >&2; exit 1; fi
if rg -q 'AKIA0000' "$fixture/result.log"; then echo "FAIL: scanner exposed a value" >&2; exit 1; fi
python3 -c 'import xml.etree.ElementTree as ET; ET.parse("docs/examples/azure/apim-policy.xml")'
echo "PASS: negative credential fixture rejected without disclosure; APIM XML is well formed"
