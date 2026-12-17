#!/usr/bin/env bash
# Membuat desktop/out/AoW2GL.jar (butuh JDK 17+). Jalankan dari mana saja.
set -e
cd "$(dirname "$0")/.."
OUT=desktop/out; rm -rf "$OUT"; mkdir -p "$OUT/classes"
javac -nowarn -encoding UTF-8 --release 17 -d "$OUT/classes" -cp app/libs/AoW2_GL_classes.jar \
  $(find app/src/main/java desktop/src -name '*.java')
(cd "$OUT/classes" && jar xf ../../../app/libs/AoW2_GL_classes.jar && rm -rf META-INF)
cp -r app/src/main/resources/. "$OUT/classes/"
cp -r app/src/main/assets "$OUT/classes/assets"
jar --create --file "$OUT/AoW2GL.jar" --main-class com.aowmod.gl.android.DesktopMain -C "$OUT/classes" .
echo "OK: $OUT/AoW2GL.jar"
