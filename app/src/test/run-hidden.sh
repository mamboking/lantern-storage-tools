#!/usr/bin/env bash
# Runs a program of the app tests on an invisible display.
# Usage: bash app/src/test/run-hidden.sh <class name> [arguments]
# Run "mvn package" first, and set JAVA_HOME to a JDK 25. The program gtk4-broadwayd is part of GTK.
set -u
cd "$(dirname "${BASH_SOURCE[0]}")/../../.." || exit 1

# Parallel runs have different process numbers, so they do not share a display.
number=$((20 + $$ % 900))
gtk4-broadwayd --address 127.0.0.1 --port $((18000 + number)) ":$number" >/dev/null 2>&1 &
display_process=$!
trap 'kill "$display_process" 2>/dev/null' EXIT
# Wait until the display accepts connections, at most five seconds.
for _ in $(seq 50); do
  (exec 3<>"/dev/tcp/127.0.0.1/$((18000 + number))") 2>/dev/null && break
  sleep 0.1
done

GDK_BACKEND=broadway BROADWAY_DISPLAY=":$number" GSK_RENDERER=cairo \
  timeout -s KILL 55 "$JAVA_HOME/bin/java" --enable-native-access=ALL-UNNAMED \
  --class-path "app/target/classes:app/target/test-classes:core/target/test-classes:app/target/lib/*" \
  "$@"
