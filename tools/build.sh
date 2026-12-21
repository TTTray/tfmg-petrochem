#!/bin/sh
# Gradle cannot build on the SMB share (it fails setting file modes), so mirror the source to local disk,
# build there, and copy the jar back into dist/.  Usage: sh tools/build.sh [gradle task...]   (default: build)
set -e
SRC="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${TFMGPETRO_BUILD_DIR:-$HOME/.cache/tfmgpetro-build}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/jdks/jdk-21.0.13.1+2}"
mkdir -p "$WORK"
rsync -a --delete --exclude build --exclude .gradle --exclude .git --exclude dist --exclude 'run/*' "$SRC/" "$WORK/"
mkdir -p "$WORK/run/mods" && rsync -a "$SRC/run/mods/" "$WORK/run/mods/" 2>/dev/null || true
# Generate on local disk, then copy back only what changed.
touch "$WORK/.stamp" && sleep 0.1
python3 "$WORK/tools/gen_data.py"
(cd "$WORK/src/main" && find . -type f -newer "$WORK/.stamp") > "$WORK/.changed"
rsync -r --inplace --files-from="$WORK/.changed" "$WORK/src/main/" "$SRC/src/main/"
rsync -r --delete --existing --ignore-existing "$WORK/src/main/" "$SRC/src/main/"   # stale files only
chmod +x "$WORK/gradlew"
cd "$WORK" && ./gradlew "${@:-build}" --console=plain
case " ${*:-build} " in *" build "*)
  mkdir -p "$SRC/dist" && cp "$WORK"/build/libs/*"$(sed -n 's/^mod_version=//p' gradle.properties)".jar "$SRC/dist/"
  echo "jar -> $SRC/dist/" ;;
esac
