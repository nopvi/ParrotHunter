#!/system/bin/sh
set -euo pipefail
moddir=${0%/*}
log() { echo "[parrothunter] $*" >&2; }
for dep in mkdir chmod; do command -v "$dep" >/dev/null || { log "Missing $dep"; exit 1; }; done
mkdir -p /data/adb/parrothunter
chmod 0700 /data/adb/parrothunter
[ -x "$moddir/system/bin/parrot-boot" ] || { log 'Module launchers are missing'; exit 1; }
log 'Launchers ready; open ParrotHunter to start the chroot'
