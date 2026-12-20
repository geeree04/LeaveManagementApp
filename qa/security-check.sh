#!/usr/bin/env bash
# Security checks against the running stack (headers, error leaks, exposed endpoints,
# session id rotation, injection at sign-in).
# Run from Git Bash with the stack up:   bash qa/security-check.sh
set -u
B="${BASE_URL:-http://localhost:8080}"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
PASS=0; FAIL=0

check() { # name expected actual
  if [ "$2" = "$3" ]; then PASS=$((PASS+1)); r=PASS; else FAIL=$((FAIL+1)); r=FAIL; fi
  printf '%-4s %-58s expected %s, got %s\n' "$r" "$1" "$2" "$3"
}
has_header() { grep -qi "^$1:" "$TMP/headers" && echo yes || echo no; }
xsrf() { awk '$6=="XSRF-TOKEN"{print $7}' "$TMP/jar" | tail -1; }
sid() { awk '$6=="JSESSIONID"{print $7}' "$TMP/jar" | tail -1; }
login() { # email password -> prints status
  curl -s -o /dev/null -b "$TMP/jar" -c "$TMP/jar" "$B/api/auth/csrf"
  curl -s -o /dev/null -w "%{http_code}" -b "$TMP/jar" -c "$TMP/jar" -X POST -H "X-XSRF-TOKEN: $(xsrf)" \
       --data-urlencode "email=$1" --data-urlencode "password=$2" "$B/api/auth/login"
}

echo "-- browser security headers on the app page"
curl -s -D "$TMP/headers" -o /dev/null "$B/"
check "Content-Security-Policy present"                      yes "$(has_header Content-Security-Policy)"
check "CSP blocks other sites' scripts (script-src 'self')"  1   "$(grep -ci "script-src 'self';" "$TMP/headers")"
check "X-Content-Type-Options: nosniff"                      yes "$(has_header X-Content-Type-Options)"
check "X-Frame-Options (no framing, against clickjacking)"   yes "$(has_header X-Frame-Options)"
check "Referrer-Policy present"                              yes "$(has_header Referrer-Policy)"
check "nginx version hidden"                                 0   "$(grep -ci '^server: nginx/' "$TMP/headers")"

echo "-- nothing extra exposed (checked signed in, so 401 can't hide it)"
login maria.manager@example.test 'Password123!' >/dev/null
for p in env beans heapdump metrics info configprops loggers; do
  check "/api/$p not available"                              404 "$(curl -s -o /dev/null -w '%{http_code}' -b "$TMP/jar" "$B/api/$p")"
done
check "Health shows status only, no details"                 0   "$(curl -s "$B/api/health" | grep -c '"components"\|"details"')"

echo "-- sign-in"
check "SQL injection in the email"                           401 "$(login "' OR '1'='1" "' OR '1'='1")"
check "SQL injection with comment"                           401 "$(login "alice.employee@example.test' --" "x")"
check "Real sign-in works"                                   204 "$(login alice.employee@example.test 'Password123!')"
first=$(sid)
check "Signing in again gives a new session id (fixation)"   204 "$(login bob.employee@example.test 'Password123!')"
check "Session id changed"                                   yes "$([ -n "$first" ] && [ "$first" != "$(sid)" ] && echo yes || echo no)"
grep -i "JSESSIONID" "$TMP/jar" | grep -q "#HttpOnly_" && h=yes || h=no
check "Session cookie is HttpOnly"                           yes "$h"

echo "-- errors don't leak internals"
curl -s -o /dev/null -b "$TMP/jar" -c "$TMP/jar" "$B/api/auth/csrf"
body=$(curl -s -b "$TMP/jar" "$B/api/leave-requests/mine?x=1" -X POST -H "X-XSRF-TOKEN: $(xsrf)" -H 'Content-Type: application/json' -d '{"leaveType":')
check "Broken JSON: no exception or stack trace in reply"    0   "$(echo "$body" | grep -ci 'exception\|trace\|at com\.\|at org\.')"
body=$(curl -s -b "$TMP/jar" -X POST -H "X-XSRF-TOKEN: $(xsrf)" "$B/api/leave-requests/abc/cancel")
check "Wrong id type: clear message, no internals"           1   "$(echo "$body" | grep -c "The value of 'id' is not valid")"

echo "Passed: $PASS  Failed: $FAIL"
[ "$FAIL" -eq 0 ]
