#!/usr/bin/env bash
# End-to-end check of the Koi-ller backend. Start the backend first, then:
#   scripts/test-api.sh            (uses http://localhost:8081)
#   BASE=http://host:port scripts/test-api.sh
# Each run registers a fresh user, so it can be run again and again.
# Needs: curl, jq.

set -u
BASE="${BASE:-http://localhost:8081}"
USER_NAME="tester$RANDOM$RANDOM"
PASS="secret123"
pass=0; fail=0

# check NAME EXPECTED_STATUS METHOD PATH [JSON_BODY] [TOKEN]
# Leaves the response body in $BODY.
check() {
  local name="$1" want="$2" method="$3" path="$4" data="${5:-}" token="${6:-}"
  local args=(-s -o /tmp/koiller-test-body.$$ -w '%{http_code}' -X "$method" "$BASE$path")
  [ -n "$data" ]  && args+=(-H 'Content-Type: application/json' -d "$data")
  [ -n "$token" ] && args+=(-H "X-Auth-Token: $token")
  local got
  got=$(curl "${args[@]}") || got="no-connection"
  BODY=$(cat /tmp/koiller-test-body.$$ 2>/dev/null); rm -f /tmp/koiller-test-body.$$
  if [ "$got" = "$want" ]; then
    printf '  PASS  %-45s %s\n' "$name" "$got"; pass=$((pass+1))
  else
    printf '  FAIL  %-45s got %s, want %s\n' "$name" "$got" "$want"
    [ -n "$BODY" ] && printf '        %s\n' "$BODY"
    fail=$((fail+1))
  fi
}

if ! curl -s -o /dev/null "$BASE"; then
  echo "Backend not reachable at $BASE. Start it with: cd backend && ./mvnw spring-boot:run"
  exit 1
fi

echo "Auth (user $USER_NAME)"
check "register new user"                201 POST /api/auth/register "{\"username\":\"$USER_NAME\",\"password\":\"$PASS\"}"
REG_TOKEN=$(jq -r '.token // empty' <<<"$BODY" 2>/dev/null)
[ -n "$REG_TOKEN" ] && echo "        register returned a token" || echo "        (no token in register response)"
check "register same name again"         409 POST /api/auth/register "{\"username\":\"$USER_NAME\",\"password\":\"$PASS\"}"
check "register with short password"     400 POST /api/auth/register "{\"username\":\"x$USER_NAME\",\"password\":\"abc\"}"
check "register with blank username"     400 POST /api/auth/register "{\"username\":\"\",\"password\":\"$PASS\"}"
LONG=$(printf 'a%.0s' $(seq 80))
check "register with 80-character password" 400 POST /api/auth/register "{\"username\":\"x$USER_NAME\",\"password\":\"$LONG\"}"
check "register with a quote in the name" 400 POST /api/auth/register "{\"username\":\"a\\\"b\",\"password\":\"$PASS\"}"
check "login with wrong password"        401 POST /api/auth/login    "{\"username\":\"$USER_NAME\",\"password\":\"wrong-pass\"}"
check "login with unknown user"          401 POST /api/auth/login    "{\"username\":\"nobody$RANDOM$RANDOM\",\"password\":\"$PASS\"}"
check "login with right password"        200 POST /api/auth/login    "{\"username\":\"$USER_NAME\",\"password\":\"$PASS\"}"
TOKEN=$(jq -r '.token // empty' <<<"$BODY" 2>/dev/null)
if [ -z "$TOKEN" ]; then
  echo "  No token from login, skipping run and leaderboard checks."
else
  [ "$TOKEN" != "$REG_TOKEN" ] && echo "        login issued a new token" || echo "        NOTE: login returned the same token as register"

  echo "Runs"
  check "submit run with valid token"    201 POST /api/runs '{"score":1200,"waveReached":4,"durationSeconds":95}' "$TOKEN"
  check "submit a better run"            201 POST /api/runs '{"score":3400,"waveReached":7,"durationSeconds":210}' "$TOKEN"
  check "submit a worse run"             201 POST /api/runs '{"score":500,"waveReached":2,"durationSeconds":40}' "$TOKEN"
  check "submit run with bad token"      401 POST /api/runs '{"score":100,"waveReached":1,"durationSeconds":10}' "not-a-real-token"
  check "submit run with negative score" 400 POST /api/runs '{"score":-5,"waveReached":1,"durationSeconds":10}' "$TOKEN"

  echo "20 runs saved at once"
  for i in $(seq 20); do
    curl -s -o /dev/null -X POST "$BASE/api/runs" -H 'Content-Type: application/json' -H "X-Auth-Token: $TOKEN" \
      -d "{\"score\":$((4400 - i * 20)),\"waveReached\":7,\"durationSeconds\":210}" &
  done
  wait

  echo "Leaderboard"
  check "get leaderboard"                200 GET /api/leaderboard
  if jq -e 'type == "array"' <<<"$BODY" >/dev/null 2>&1; then
    n=$(jq 'length' <<<"$BODY")
    [ "$n" -le 10 ] && echo "        $n entries (max 10): ok" || { echo "  FAIL  leaderboard has $n entries, want at most 10"; fail=$((fail+1)); }
    best=$(jq -r --arg u "$USER_NAME" '.[] | select(.username == $u) | .bestScore' <<<"$BODY")
    if [ -n "$best" ]; then
      [ "$best" = "4380" ] && { echo "  PASS  best score is 4380, the highest of the 20"; pass=$((pass+1)); } \
                           || { echo "  FAIL  best score is $best, want 4380"; fail=$((fail+1)); }
    else
      echo "        $USER_NAME not in the top 10 (fine if 10 players score higher)"
    fi
    sorted=$(jq '[.[].bestScore] as $s | $s == ($s | sort | reverse)' <<<"$BODY")
    [ "$sorted" = "true" ] && { echo "  PASS  sorted highest first"; pass=$((pass+1)); } \
                           || { echo "  FAIL  leaderboard is not sorted highest first"; fail=$((fail+1)); }
  fi
fi

echo
echo "$pass passed, $fail failed"
[ "$fail" -eq 0 ]
