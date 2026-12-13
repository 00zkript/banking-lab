#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
docker compose config -q
docker compose up -d --wait
# init scripts only run for new volumes; ensure test DB exists on reused volumes.
if ! docker compose exec -T postgres psql -U banking -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname='banking_test'" | grep -qx 1; then
    docker compose exec -T postgres createdb -U banking banking_test
fi
docker compose ps
