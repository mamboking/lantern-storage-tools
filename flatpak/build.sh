#!/usr/bin/env bash
# Builds the Flatpak and installs it for this user.
set -euo pipefail

projectFolder="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
flatpakFolder="$projectFolder/flatpak"
buildFolder="$flatpakFolder/build"
applicationId=tech.overtondata.LanternStorage
: "${JAVA_HOME:?Set JAVA_HOME to the folder of a JDK 25.}"

(cd "$projectFolder" && mvn -q -B -DskipTests package)

rm -rf "${buildFolder:?}"
mkdir -p "$buildFolder"
flatpak build-init "$buildFolder/app" "$applicationId" \
  org.gnome.Platform org.gnome.Platform 51

files="$buildFolder/app/files"
"$JAVA_HOME/bin/jlink" \
  --add-modules java.base,java.logging,java.xml,java.sql,java.desktop,jdk.unsupported \
  --strip-debug --no-header-files --no-man-pages --output "$files/jre"
mkdir -p "$files/bin" "$files/lib/java" "$files/share/applications" "$files/share/metainfo" \
  "$files/share/icons/hicolor/scalable/apps" "$files/share/icons/hicolor/symbolic/apps"
cp "$projectFolder"/app/target/lantern-app-*.jar "$projectFolder"/app/target/lib/*.jar \
  "$files/lib/java/"
cp "$flatpakFolder/$applicationId.desktop" "$files/share/applications/"
cp "$flatpakFolder/$applicationId.metainfo.xml" "$files/share/metainfo/"
cp "$flatpakFolder/$applicationId.svg" "$files/share/icons/hicolor/scalable/apps/"
cp "$flatpakFolder/$applicationId-symbolic.svg" "$files/share/icons/hicolor/symbolic/apps/"

cat > "$files/bin/lantern-storage" <<'LAUNCHER'
#!/bin/sh
exec /app/jre/bin/java -Xmx64m -XX:+UseCompactObjectHeaders -XX:+UseSerialGC \
  -XX:TieredStopAtLevel=1 \
  --enable-native-access=ALL-UNNAMED --class-path '/app/lib/java/*' \
  tech.overtondata.lantern.app.LanternApp "$@"
LAUNCHER
chmod +x "$files/bin/lantern-storage"

flatpak build-finish "$buildFolder/app" --command=lantern-storage \
  --socket=wayland --socket=fallback-x11 --share=ipc --device=dri \
  --talk-name=org.freedesktop.Flatpak
flatpak build-export "$buildFolder/repo" "$buildFolder/app"
flatpak build-bundle "$buildFolder/repo" "$buildFolder/lantern-storage.flatpak" "$applicationId"
flatpak install --user --noninteractive --or-update "$buildFolder/lantern-storage.flatpak"
