#!/usr/bin/env bash
# Stops the machine that vm/start.sh started, and no other machine.
set -euo pipefail
source "$(dirname "$0")/common.sh"

if ! machineRuns; then
  echo "The machine does not run."
  exit 0
fi
# The machine is throwaway, so it does not wait for its services to end.
runInMachine sudo systemctl poweroff --force || true
for ((second = 0; second < 60; second++)); do
  if ! machineRuns; then
    rm -f "$machineFolder/machine.pid"
    echo "The machine stopped."
    exit 0
  fi
  sleep 1
done
echo "The machine still runs after 60 seconds. Its process ID is $(cat "$machineFolder/machine.pid")." >&2
exit 1
