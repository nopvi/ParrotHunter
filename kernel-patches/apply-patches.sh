#!/usr/bin/env bash
set -euo pipefail
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
kernel= defconfig= out=
log() { printf '[kernel] %s\n' "$*"; }
die() { log "$*" >&2; exit 1; }
while (($#)); do
    case "$1" in
        --kernel-dir|--defconfig|--output) (($# >= 2)) || die "Missing value for $1"
            case "$1" in --kernel-dir) kernel=$2;; --defconfig) defconfig=$2;; --output) out=$2;; esac; shift 2;;
        --help) echo 'Usage: apply-patches.sh --kernel-dir PATH --defconfig FILE [--output DIR]'; exit 0;;
        *) die "Unknown argument: $1";;
    esac
done
for dep in git make realpath grep cp mkdir date; do command -v "$dep" >/dev/null || die "Missing dependency: $dep"; done
[[ -n $kernel && -n $defconfig ]] || die '--kernel-dir and --defconfig are required'
kernel=$(realpath -- "$kernel")
[[ -f $kernel/Makefile && -f $kernel/scripts/kconfig/merge_config.sh ]] || die 'Not a supported Linux kernel source tree'
if [[ ! -f $defconfig ]]; then defconfig="$kernel/$defconfig"; fi
[[ -f $defconfig ]] || die "Defconfig not found: $defconfig"
defconfig=$(realpath -- "$defconfig")
out=$(realpath -m -- "${out:-$kernel/out/parrothunter}")
[[ $out != "$kernel" && $out != / ]] || die 'Use a separate output directory'
mkdir -p "$out"
for patch in "$here"/patches/*.patch; do
    if git -C "$kernel" apply --check "$patch" 2>/dev/null; then
        git -C "$kernel" apply "$patch"
        log "Applied $(basename "$patch")"
    elif git -C "$kernel" apply --reverse --check "$patch" 2>/dev/null; then
        log "Already applied: $(basename "$patch")"
    else die "Patch does not apply cleanly: $patch (source was not reset)"; fi
done
[[ ! -e $out/.config ]] || cp -p "$out/.config" "$out/.config.before-parrothunter.$(date +%s)"
cp "$defconfig" "$out/.config"
ARCH=${ARCH:-arm64} "$kernel/scripts/kconfig/merge_config.sh" -m -O "$out" "$out/.config" \
    "$here/configs/parrothunter.config" "$kernel/scripts/parrothunter/wifi.config" "$kernel/scripts/parrothunter/usb.config"
make -C "$kernel" O="$out" ARCH="${ARCH:-arm64}" olddefconfig
missing=0
while IFS= read -r flag; do
    [[ $flag == CONFIG_* ]] || continue
    if ! grep -Fxq "$flag" "$out/.config"; then
        log "Unavailable/dependency-adjusted: $flag" >&2
        missing=$((missing + 1))
    fi
done < "$here/configs/parrothunter.config"
log "Prepared $out/.config ($missing adjusted/unsupported symbols); review before building"
log "Build with your device toolchain: make -C '$kernel' O='$out' ARCH='${ARCH:-arm64}' ..."
