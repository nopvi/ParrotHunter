#!/system/bin/sh
set -euo pipefail
[ -n "${MODPATH:-}" ] || { echo '[parrothunter] MODPATH missing' >&2; exit 1; }
log() { ui_print "[parrothunter] $*"; }
die() { abort "[parrothunter] $*"; }
for dep in od dd cp mkdir chmod chown wc date tr; do command -v "$dep" >/dev/null || die "Missing installer dependency: $dep"; done
device_arch=${ARCH:-}
if [ -z "$device_arch" ] && command -v getprop >/dev/null 2>&1; then device_arch=$(getprop ro.product.cpu.abi); fi
if [ -z "$device_arch" ]; then device_arch=$(uname -m); fi
case "$device_arch" in arm64|arm64-v8a|aarch64) :;; *) die "This module requires ARM64 Android (detected $device_arch)";; esac
busybox=
for candidate in /data/adb/magisk/busybox /data/adb/ksu/bin/busybox /data/adb/ap/bin/busybox; do
    if [ -x "$candidate" ]; then busybox=$candidate; break; fi
done
[ -n "$busybox" ] || die 'Magisk/KernelSU BusyBox was not found'
archive="$MODPATH/system/media/bootanimation.zip"
[ -s "$archive" ] || die 'bootanimation.zip is missing; build the module with make module'
# Read local ZIP headers directly; Android unzip applets do not expose compression methods.
zip_bytes() { dd if="$archive" bs=1 skip="$1" count="$2" 2>/dev/null | od -An -v -tu1; }
offset=0 entries=0
total=$(wc -c < "$archive")
while [ "$offset" -lt "$total" ]; do
    set -- $(zip_bytes "$offset" 30)
    [ "$#" -ge 4 ] || die 'Truncated ZIP header'
    if [ "$1 $2 $3 $4" = '80 75 1 2' ]; then break; fi
    [ "$#" = 30 ] && [ "$1 $2 $3 $4" = '80 75 3 4' ] || die 'Invalid ZIP local header'
    shift 6
    flags=$(( $1 + 256 * $2 )); method=$(( $3 + 256 * $4 ))
    [ "$method" = 0 ] && [ "$flags" = 0 ] || die 'Boot animation must be zip -0 (stored, no flags/encryption/data descriptors)'
    shift 12
    compressed=$(( $1 + 256*$2 + 65536*$3 + 16777216*$4 )); shift 4
    expanded=$(( $1 + 256*$2 + 65536*$3 + 16777216*$4 )); shift 4
    namesize=$(( $1 + 256*$2 )); extrasize=$(( $3 + 256*$4 ))
    [ "$compressed" = "$expanded" ] && [ "$namesize" -gt 0 ] || die 'Invalid stored entry'
    offset=$((offset + 30 + namesize + extrasize + compressed))
    [ "$offset" -le "$total" ] || die 'ZIP entry exceeds archive size'
    entries=$((entries + 1))
done
[ "$entries" -ge 3 ] && [ "$offset" -lt "$total" ] || die 'Boot animation is incomplete'
state=/data/adb/parrothunter
mkdir -p "$state/backups" "$MODPATH/system/bin/ph-tools"
chmod 0700 "$state" "$state/backups"
backup="$state/backups/$(date +%Y%m%d-%H%M%S)-$$"
mkdir "$backup"
for source in /system/media/bootanimation.zip /product/media/bootanimation.zip /my_product/media/bootanimation.zip; do
    if [ -f "$source" ]; then
        name=$(printf '%s' "$source" | tr / _)
        cp -p "$source" "$backup/$name"
        log "Backed up $source to $backup/$name"
    fi
done
# Product is a standard Magisk mount target; my_product needs OEM-specific support.
if [ -f /product/media/bootanimation.zip ]; then
    mkdir -p "$MODPATH/system/product/media"
    cp "$archive" "$MODPATH/system/product/media/bootanimation.zip"
fi
if [ -f /my_product/media/bootanimation.zip ]; then
    log 'OEM uses /my_product/media; see module README for device-specific overlay mapping'
fi
for applet in mount umount mountpoint chroot readlink tac grep awk sed find stat sha256sum \
    timeout dd od tar xz head wc id mkdir rmdir chmod chown cp mv rm ln cat ls touch date tr; do
    ln -sf "$busybox" "$MODPATH/system/bin/ph-tools/$applet"
done
set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm_recursive "$MODPATH/system/bin" 0 0 0755 0755
set_perm "$MODPATH/post-fs-data.sh" 0 0 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$archive" 0 0 0644
[ ! -f "$MODPATH/system/product/media/bootanimation.zip" ] || set_perm "$MODPATH/system/product/media/bootanimation.zip" 0 0 0644
log "Verified $entries uncompressed animation entries; existing partitions were not written"
log 'Install rootfs separately. Chroot, KeX and HID do not autostart.'
