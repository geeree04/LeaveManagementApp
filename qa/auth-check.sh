#!/usr/bin/env bash
# Direct API checks for authentication (task #4). Run with the stack up:
#   bash qa/auth-check.sh            (Git Bash on Windows, or any bash)
# Uses only curl. Prints each check with the expected and actual HTTP status.
set -u
B="${BASE_URL:-http://localhost:8080}"
JAR="$(mktemp)"; trap 'rm -f "$JAR"' EXIT
PASS=0; FAIL=0

status() { curl -s -o /dev/null -w "%{http_code}" -b "$JAR" -c "$JAR" "$@"; }
xsrf()   { awk '$6=="XSRF-TOKEN"{print $7}' "$JAR" | tail -1; }
sid()    { awk '$6=="JSESSIONID"{print $7}' "$JAR" | tail -1; }
check()  { # name expected actual
  if [ "$2" = "$3" ]; then PASS=$((PASS+1)); r=PASS; else FAIL=$((FAIL+1)); r=FAIL; fi
  printf '%-4s %-48s expected %s, got %s\n' "$r" "$1" "$2" "$3"
}
login()  { status -X POST -H "X-XSRF-TOKEN: $(xsrf)" --data-urlencode "email=$1" --data-urlencode "password=$2" "$B/api/auth/login"; }

check "GET /api/auth/me while signed out"            401 "$(status "$B/api/auth/me")"
check "GET a protected API while signed out"         401 "$(status "$B/api/leave-requests")"
check "GET /api/auth/csrf (sets XSRF-TOKEN cookie)"  200 "$(status "$B/api/auth/csrf")"
check "Login without the CSRF header"                403 "$(status -X POST -d 'email=alice.employee@example.test&password=Password123!' "$B/api/auth/login")"
check "Login with a wrong password"                  401 "$(login alice.employee@example.test wrong)"
check "Login with an unknown email"                  401 "$(login nobody@example.test 'Password123!')"
before="$(sid)"
check "Login as Alice (email in mixed case)"         204 "$(login ALICE.Employee@example.test 'Password123!')"
[ "$before" != "$(sid)" ] && r=yes || r=no
check "Session id changes on login"                  yes "$r"
check "GET /api/auth/me while signed in"             200 "$(status "$B/api/auth/me")"
check "Logout with a wrong CSRF token"               403 "$(status -X POST -H 'X-XSRF-TOKEN: wrong' "$B/api/auth/logout")"
status "$B/api/auth/csrf" >/dev/null
check "Logout"                                       204 "$(status -X POST -H "X-XSRF-TOKEN: $(xsrf)" "$B/api/auth/logout")"
check "GET /api/auth/me after logout"                401 "$(status "$B/api/auth/me")"

echo "Passed: $PASS  Failed: $FAIL"
[ "$FAIL" -eq 0 ]
