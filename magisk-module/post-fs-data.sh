#!/system/bin/sh
set -euo pipefail
log() { echo "[parrothunter] $*" >&2; }
for dep in mkdir chmod; do command -v "$dep" >/dev/null || { log "Missing $dep"; exit 1; }; done
mkdir -p /data/adb/parrothunter /data/local
chmod 0700 /data/adb/parrothunter
# Mounts are user initiated; no boot-time chroot, USB changes or SELinux changes.
