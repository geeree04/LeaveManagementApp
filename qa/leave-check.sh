#!/usr/bin/env bash
# Direct API checks for access rules (task #5) and the leave API (task #6).
# Run from Git Bash with the stack up:   bash qa/leave-check.sh
# Uses dates far in the future (a different week on each run) so it can be re-run safely.
set -u
B="${BASE_URL:-http://localhost:8080}"
PW='Password123!'
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
PASS=0; FAIL=0

check() { # name expected actual
  if [ "$2" = "$3" ]; then PASS=$((PASS+1)); r=PASS; else FAIL=$((FAIL+1)); r=FAIL; fi
  printf '%-4s %-58s expected %s, got %s\n' "$r" "$1" "$2" "$3"
}
xsrf() { awk '$6=="XSRF-TOKEN"{print $7}' "$TMP/$1" | tail -1; }
session() { # name email -> cookie jar $TMP/name, signed in
  curl -s -o /dev/null -b "$TMP/$1" -c "$TMP/$1" "$B/api/auth/csrf"
  curl -s -o /dev/null -b "$TMP/$1" -c "$TMP/$1" -X POST -H "X-XSRF-TOKEN: $(xsrf "$1")" \
       --data-urlencode "email=$2" --data-urlencode "password=$PW" "$B/api/auth/login"
  curl -s -o /dev/null -b "$TMP/$1" -c "$TMP/$1" "$B/api/auth/csrf"
}
call() { # who method path [json] -> body in $TMP/body, prints status
  local who=$1 method=$2 path=$3 data=${4:-}
  local args=(-s -o "$TMP/body" -w "%{http_code}" -b "$TMP/$who" -c "$TMP/$who" -X "$method"
              -H "X-XSRF-TOKEN: $(xsrf "$who")" -H "Content-Type: application/json")
  [ -n "$data" ] && args+=(-d "$data")
  curl "${args[@]}" "$B$path"
}
id_of() { grep -o '"id":[0-9]*' "$TMP/body" | head -1 | cut -d: -f2; }
req() { printf '{"leaveType":"%s","startDate":"%s","endDate":"%s"}' "$1" "$2" "$3"; }

TODAY=$(date +%F)
day() { date -d "$MON +$1 days" +%F; }
pick_week() { # a random Monday 1 to 40 years ahead, so re-runs don't collide with earlier runs
  local weeks=$(( 52 + (RANDOM * 32768 + RANDOM) % 2000 ))
  MON=$(date -d "+$(( 8 - $(date +%u) + 7 * weeks )) days" +%F)
}

session alice alice.employee@example.test
session bob   bob.employee@example.test
session maria maria.manager@example.test
: > "$TMP/anon"

echo "-- access rules (task #5)"
check "Signed out: list my requests"                         401 "$(call anon GET /api/leave-requests/mine)"
for attempt in 1 2 3 4 5; do  # retry only if an earlier run already used this week
  pick_week; s=$(call alice POST /api/leave-requests "$(req ANNUAL "$(day 0)" "$(day 1)")")
  [ "$s" != 409 ] && break
done
check "Alice creates a request (Mon-Tue)"                    201 "$s"
A1=$(id_of)
check "Bob cancels Alice's request"                          403 "$(call bob POST /api/leave-requests/$A1/cancel)"
check "Alice lists everyone's requests (manager only)"       403 "$(call alice GET /api/leave-requests)"
check "Alice approves (manager only)"                        403 "$(call alice POST /api/leave-requests/$A1/approve)"
check "Maria requests leave (employees only)"                403 "$(call maria POST /api/leave-requests "$(req ANNUAL "$(day 7)" "$(day 7)")")"
check "Bob's list contains only Bob's requests"              0   "$(call bob GET /api/leave-requests/mine >/dev/null; grep -o '"email":"[^"]*"' "$TMP/body" | grep -c alice)"

echo "-- leave rules (task #6)"
check "Annual leave starting yesterday"                      400 "$(call alice POST /api/leave-requests "$(req ANNUAL "$(date -d "$TODAY -1 day" +%F)" "$TODAY")")"
check "End date before start date"                           400 "$(call alice POST /api/leave-requests "$(req ANNUAL "$(day 2)" "$(day 1)")")"
check "Weekend only (Sat-Sun)"                               400 "$(call alice POST /api/leave-requests "$(req ANNUAL "$(day 5)" "$(day 6)")")"
check "Sick leave booked ahead without a note"               400 "$(call alice POST /api/leave-requests "$(req SICK "$(day 2)" "$(day 2)")")"
check "Overlaps Alice's own pending request"                 409 "$(call alice POST /api/leave-requests "$(req OTHER "$(day 1)" "$(day 2)")")"
check "Same dates for Bob are fine"                          201 "$(call bob POST /api/leave-requests "$(req ANNUAL "$(day 0)" "$(day 1)")")"
B1=$(id_of)

echo "-- decisions (task #6)"
check "Manager queue (PENDING) loads"                        200 "$(call maria GET '/api/leave-requests?status=PENDING')"
check "Alice's request is in the queue"                      1   "$(grep -c "\"id\":$A1," "$TMP/body")"
check "Reject without a comment"                             400 "$(call maria POST /api/leave-requests/$B1/reject '{"comment":"  "}')"
check "Maria approves Alice's request"                       200 "$(call maria POST /api/leave-requests/$A1/approve '{"comment":"Enjoy"}')"
check "Approving it again (first action wins)"               409 "$(call maria POST /api/leave-requests/$A1/approve)"
check "Alice cancels it after approval"                      409 "$(call alice POST /api/leave-requests/$A1/cancel)"
check "Maria rejects Bob's request with a comment"           200 "$(call maria POST /api/leave-requests/$B1/reject '{"comment":"Team offsite"}')"
check "Bob sees REJECTED and the comment"                    1   "$(call bob GET /api/leave-requests/mine >/dev/null; sed 's/},{"id"/}\n{"id"/g' "$TMP/body" | grep "^\[\?{\"id\":$B1," | grep -c '"status":"REJECTED".*Team offsite')"
check "Alice creates another request"                        201 "$(call alice POST /api/leave-requests "$(req OTHER "$(day 14)" "$(day 14)")")"
A2=$(id_of)
check "Alice cancels her pending request"                    200 "$(call alice POST /api/leave-requests/$A2/cancel)"
check "Maria approves the cancelled request"                 409 "$(call maria POST /api/leave-requests/$A2/approve)"
check "Unknown request id"                                   404 "$(call maria POST /api/leave-requests/99999999/approve)"

echo "Passed: $PASS  Failed: $FAIL"
[ "$FAIL" -eq 0 ]
