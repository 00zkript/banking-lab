#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if (( $# > 1 )); then echo "Usage: bash scripts/lab14-secrets.sh [fixture-directory]" >&2; exit 2; fi
if (( $# == 1 )); then
    paths=("$1")
else
    paths=(src scripts docs specs .github .mvn pom.xml compose.yaml README.md AGENTS.md .gitignore)
fi
# Print paths only, never a matching credential. This is a limited heuristic, not a full audit.
pattern='AKIA[0-9A-Z]{16}|ASIA[0-9A-Z]{16}|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,}|-----BEGIN ([A-Z ]+)?PRIVATE KEY-----'
set +e
matches="$(rg --hidden --files-with-matches -- "$pattern" "${paths[@]}")"
status=$?
set -e
if (( status == 0 )); then
    echo "FAIL: possible credentials in these files (values suppressed):" >&2
    echo "$matches" >&2
    exit 1
fi
if (( status != 1 )); then echo "FAIL: scanner could not inspect all requested paths" >&2; exit "$status"; fi
echo "PASS: no supported credential patterns in inspected paths"
