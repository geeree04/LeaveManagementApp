#!/usr/bin/env bash
# Regression run: every direct API check script in qa/, one after another.
# Run from Git Bash with the stack up (docker compose up -d --wait):
#   bash qa/run-all.sh
# Exits non-zero if any check fails, so a change that breaks earlier work shows up straight away.
set -u
cd "$(dirname "$0")"
failed=0
for script in *-check.sh; do
  echo "=== $script"
  bash "$script" || failed=1
  echo
done
if [ "$failed" -eq 0 ]; then echo "ALL CHECKS PASSED"; else echo "SOME CHECKS FAILED"; fi
exit "$failed"
