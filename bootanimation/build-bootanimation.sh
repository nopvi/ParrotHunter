#!/usr/bin/env bash
set -euo pipefail
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
res=1080x2400 fps=30 frames= output="$here/../build/bootanimation.zip"
log() { printf '[bootanimation] %s\n' "$*"; }
die() { log "$*" >&2; exit 1; }
while (($#)); do
    case "$1" in
        --res|--fps|--frames|--output) (($# >= 2)) || die "Missing value for $1"
            case "$1" in --res) res=$2;; --fps) fps=$2;; --frames) frames=$2;; --output) output=$2;; esac; shift 2;;
        --help) echo 'Usage: build-bootanimation.sh [--res 1080x2400] [--fps 30] [--frames DIR] [--output FILE]'; exit 0;;
        *) die "Unknown argument: $1";;
    esac
done
[[ $res =~ ^([1-9][0-9]{1,3})x([1-9][0-9]{1,3})$ ]] || die 'Resolution must be WIDTHxHEIGHT (10..9999)'
width=${BASH_REMATCH[1]} height=${BASH_REMATCH[2]}
[[ $fps =~ ^[1-9][0-9]?$ ]] && ((fps <= 60)) || die 'FPS must be 1..60'
for dep in python3 zip mktemp; do command -v "$dep" >/dev/null || die "Missing dependency: $dep"; done
python3 -c 'from PIL import Image' || die 'Install python3-pil (Pillow)'
mkdir -p -- "$(dirname -- "$output")"
output=$(realpath -m -- "$output")
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/part0" "$work/part1"
if [[ -n $frames ]]; then
    python3 "$here/frames.py" --import-dir "$frames" --dest "$work" --width "$width" --height "$height"
else
    python3 "$here/frames.py" --dest "$work" --width "$width" --height "$height"
fi
sed -e "s/@WIDTH@/$width/g" -e "s/@HEIGHT@/$height/g" -e "s/@FPS@/$fps/g" "$here/desc.txt.template" > "$work/desc.txt"
# Replace rather than update: old ZIP entries must not survive a rebuild.
(cd "$work" && zip -0 -X -q "$work/bootanimation.zip" desc.txt part0/*.png part1/*.png)
python3 "$here/verify.py" "$work/bootanimation.zip"
mv -- "$work/bootanimation.zip" "$output"
log "Built $output ($res at $fps FPS)"
