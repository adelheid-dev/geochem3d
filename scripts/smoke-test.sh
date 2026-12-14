#!/usr/bin/env bash
# Smoke test da API GeoChem3D (REST + WebSocket) contra um servidor em execução.
# Uso: ./scripts/smoke-test.sh [http://localhost:7070]
# Requer: curl, jq, node >= 22 (WebSocket nativo).
set -uo pipefail
BASE="${1:-http://localhost:7070}"
DIR="$(cd "$(dirname "$0")" && pwd)"
JSON='Content-Type: application/json'
pass=0; fail=0

check() { # check "descrição" comando [args...]
  local desc="$1"; shift
  if "$@"; then echo "  ✔ $desc"; pass=$((pass + 1)); else echo "  ✘ $desc"; fail=$((fail + 1)); fi
}
eq()      { [ "$1" = "$2" ]; }
get()     { curl -fsS "$@"; }
status()  { curl -s -o /dev/null -w '%{http_code}' "$@"; }
has()     { curl -fsS "$1" | grep -q "$2"; }

echo "Smoke test em $BASE"

health=$(get "$BASE/api/health")
check "GET /api/health → status ok"           eq "$(jq -r .status <<<"$health")" ok

world=$(get "$BASE/api/world")
check "GET /api/world → 8 nações"             eq "$(jq '.nations | length' <<<"$world")" 8
check "GET /api/world → rotas com 65 pontos"  eq "$(jq -c '[.routes[].arc | length] | unique' <<<"$world")" "[65]"

get -X POST "$BASE/api/sim/reset" -H "$JSON" -d '{"seed":7}' > /dev/null
state=$(get -X POST "$BASE/api/sim/step?n=30")
check "POST /api/sim/step?n=30 → tick 30"    eq "$(jq .tick <<<"$state")" 30
check "estado com mercados de 4 metais"       eq "$(jq '.markets | length' <<<"$state")" 4

tmp=$(mktemp)
code=$(curl -s -o "$tmp" -w '%{http_code}' -X POST "$BASE/api/blockades" -H "$JSON" \
       -d '{"name":"Smoke","lat":2.5,"lon":101.5,"radiusKm":800,"ttl":10}')
check "POST /api/blockades → 201"             eq "$code" 201
bid=$(jq -r .id "$tmp"); rm -f "$tmp"
check "DELETE /api/blockades/{id} → 204"      eq "$(status -X DELETE "$BASE/api/blockades/$bid")" 204
check "DELETE de id inexistente → 404"        eq "$(status -X DELETE "$BASE/api/blockades/NAO_EXISTE")" 404

rel=$(get -X PUT "$BASE/api/relations/BRA/CHN" -H "$JSON" -d '{"embargo":true}')
check "PUT /api/relations/BRA/CHN → ok"       eq "$(jq .ok <<<"$rel")" true
route=$(get -X POST "$BASE/api/sim/step?n=1" | jq -r '.routes[] | select(.id == "CARAJAS->BAOSHAN") | .status')
check "embargo fecha CARAJAS->BAOSHAN"        eq "$route" EMBARGO

refine=$(get -X POST "$BASE/api/chemistry/refine" -H "$JSON" \
         -d '{"processId":"AL_HALL","oreTonnes":1000,"oreGrade":1,"targetPurity":0.999}')
check "POST /api/chemistry/refine → viável"   eq "$(jq .feasible <<<"$refine")" true
check "Hall-Héroult consome energia elétrica" eq "$(jq '.electricMWh > 0' <<<"$refine")" true

check "entrada inválida → 400" \
  eq "$(status -X POST "$BASE/api/blockades" -H "$JSON" -d '{}')" 400
check "processo inexistente → 400" \
  eq "$(status -X POST "$BASE/api/chemistry/refine" -H "$JSON" -d '{"processId":"X","oreTonnes":1,"oreGrade":1,"targetPurity":0.9}')" 400
check "GET / → frontend (index.html)"         has "$BASE/" GeoChem3D
check "WS /ws/state → topology + state"       node "$DIR/ws-check.mjs" "$BASE"

echo "Resultado: $pass ok, $fail falha(s)"
[ "$fail" -eq 0 ]
