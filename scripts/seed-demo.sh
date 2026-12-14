#!/usr/bin/env bash
# Fills the leaderboard with demo players and runs, through the real API
# (so passwords are hashed and runs go through the same transactional save).
# Start the backend first, then:  scripts/seed-demo.sh
# Safe to run twice: existing demo players just log in and add more runs.
# All demo accounts use the password below. Needs: curl, jq.

set -u
BASE="${BASE:-http://localhost:8081}"
PASS="demo-pass"
PLAYERS=(carp_diem finding_nemo koi_boy sushi_hunter tanuki pond_raider gill_bates el_salmon)

if ! curl -s -o /dev/null "$BASE"; then
  echo "Backend not reachable at $BASE. Start it with: cd backend && ./mvnw spring-boot:run"
  exit 1
fi

post() { # post PATH JSON [TOKEN] -> prints body, returns 0 on 2xx
  local args=(-s -w '\n%{http_code}' -X POST "$BASE$1" -H 'Content-Type: application/json' -d "$2")
  [ -n "${3:-}" ] && args+=(-H "X-Auth-Token: $3")
  local out code
  out=$(curl "${args[@]}"); code=${out##*$'\n'}
  printf '%s' "${out%$'\n'*}"
  [ "${code:0:1}" = "2" ]
}

for name in "${PLAYERS[@]}"; do
  creds="{\"username\":\"$name\",\"password\":\"$PASS\"}"
  body=$(post /api/auth/register "$creds") || body=$(post /api/auth/login "$creds") || {
    echo "  $name: could not register or log in, skipped"; continue; }
  token=$(jq -r '.token // empty' <<<"$body")
  [ -z "$token" ] && { echo "  $name: no token in response, skipped"; continue; }

  runs=$((2 + RANDOM % 3)); ok=0
  for _ in $(seq "$runs"); do
    wave=$((1 + RANDOM % 12))
    score=$((wave * 400 + RANDOM % 600))
    secs=$((wave * 25 + RANDOM % 40))
    post /api/runs "{\"score\":$score,\"waveReached\":$wave,\"durationSeconds\":$secs}" "$token" >/dev/null && ok=$((ok+1))
  done
  echo "  $name: $ok/$runs runs saved"
done

echo
echo "Leaderboard now:"
curl -s "$BASE/api/leaderboard" | jq -r '.[] | "  \(.bestScore)\t\(.username)"' 2>/dev/null \
  || echo "  (could not read /api/leaderboard)"
