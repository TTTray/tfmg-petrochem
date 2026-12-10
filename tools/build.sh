#!/bin/sh
# Gradle cannot build on the SMB share (it fails setting file modes), so mirror the source to local disk,
# build there, and copy the jar back into dist/.  Usage: sh tools/build.sh [gradle task...]   (default: build)
set -e
SRC="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${TFMGPETRO_BUILD_DIR:-$HOME/.cache/tfmgpetro-build}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/jdks/jdk-21.0.13.1+2}"
python3 "$SRC/tools/gen_data.py"
mkdir -p "$WORK"
rsync -a --delete --exclude build --exclude .gradle --exclude .git --exclude dist --exclude 'run/*' "$SRC/" "$WORK/"
mkdir -p "$WORK/run/mods" && rsync -a "$SRC/run/mods/" "$WORK/run/mods/" 2>/dev/null || true
chmod +x "$WORK/gradlew"
cd "$WORK" && ./gradlew "${@:-build}" --console=plain
mkdir -p "$SRC/dist" && cp "$WORK"/build/libs/*.jar "$SRC/dist/"
echo "jar -> $SRC/dist/"
