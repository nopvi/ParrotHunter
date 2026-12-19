#!/usr/bin/env bash
set -euo pipefail
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
log() { printf '[module] %s\n' "$*"; }
for dep in zip python3 cp mktemp mkdir chmod mv sha256sum; do command -v "$dep" >/dev/null || { log "Missing dependency: $dep" >&2; exit 1; }; done
[[ -s $here/build/bootanimation.zip ]] || "$here/bootanimation/build-bootanimation.sh"
python3 "$here/bootanimation/verify.py" "$here/build/bootanimation.zip"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
cp -a "$here/magisk-module/." "$work/"
mkdir -p "$work/META-INF/com/google/android"
cp "$here/META-INF/com/google/android/update-binary" "$here/META-INF/com/google/android/updater-script" "$work/META-INF/com/google/android/"
mkdir -p "$work/system/media" "$work/system/bin"
cp "$here/build/bootanimation.zip" "$work/system/media/bootanimation.zip"
cp "$here"/chroot-scripts/parrot-* "$work/system/bin/"
chmod 0755 "$work"/*.sh "$work"/system/bin/parrot-* "$work/META-INF/com/google/android/update-binary"
mkdir -p "$here/build"
(cd "$work" && zip -q -r -X "$work/module.zip" . -x module.zip)
mv "$work/module.zip" "$here/build/parrothunter-magisk.zip"
(cd "$here/build" && sha256sum parrothunter-magisk.zip > parrothunter-magisk.zip.sha256)
log "Built $here/build/parrothunter-magisk.zip"
