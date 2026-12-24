#!/usr/bin/env bash
# Records the sample samples/virtual-machine. Needs JAVA_HOME with Java 25.
set -euo pipefail
source "$(dirname "$0")/common.sh"
cd "$(dirname "$0")/.."

javaFolder="$machineFolder/java"
mvn --batch-mode --quiet -DskipTests package
if [ ! -d "$javaFolder" ]; then
  "$JAVA_HOME/bin/jlink" --output "$javaFolder" --strip-debug --no-header-files --no-man-pages \
    --add-modules java.base,java.logging,java.xml,java.sql,java.desktop,jdk.unsupported
fi

runInMachine rm -rf recorder
runInMachine mkdir recorder
scp -q -r -P "$sshPort" "${sshOptions[@]}" "$javaFolder" core/target/classes \
  core/target/test-classes core/target/lib "$sshTarget:recorder/"
runInMachine "cd recorder && java/bin/java --class-path 'classes:test-classes:lib/*' \
  tech.overtondata.lantern.sample.SampleRecorder virtual-machine --sudo"
rm -rf samples/virtual-machine
scp -q -r -P "$sshPort" "${sshOptions[@]}" "$sshTarget:recorder/virtual-machine" samples/
echo "The new sample is in samples/virtual-machine."
