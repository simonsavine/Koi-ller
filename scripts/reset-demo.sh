#!/usr/bin/env bash
# Removes the throwaway "tester..." accounts that scripts/test-api.sh creates (and their runs),
# then re-seeds the demo players. Run before a demo, with the backend running.
set -eu
DB="${DB:-koiller}"
cd "$(dirname "$0")"

psql -q "$DB" <<'SQL'
BEGIN;
DELETE FROM runs    WHERE player_id IN (SELECT id FROM players WHERE username LIKE 'tester%');
DELETE FROM players WHERE username LIKE 'tester%';
COMMIT;
SQL
echo "Removed test accounts."
./seed-demo.sh
