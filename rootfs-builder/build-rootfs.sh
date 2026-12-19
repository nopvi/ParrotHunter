#!/usr/bin/env bash
set -euo pipefail
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
work="$here/../build/rootfs-work" output="$here/../build/parrothunter-rootfs-arm64.tar.xz"
cache="${APT_CACHE_DIR:-$here/../build/apt-cache}" suite="${PARROT_SUITE:-echo}"
mirror="${PARROT_MIRROR:-https://deb.parrot.sh/parrot}"
key_url=https://deb.parrot.sh/parrot/misc/parrotsec.gpg
key_fpr=B711822346552E4D92DA02DF7A8286AF0E81EE4A
log() { printf '[rootfs] %s\n' "$*"; }
die() { log "$*" >&2; exit 1; }
while (($#)); do
    case "$1" in
        --work-dir|--output|--cache-dir) (($# >= 2)) || die "Missing value for $1"
            case "$1" in --work-dir) work=$2;; --output) output=$2;; --cache-dir) cache=$2;; esac; shift 2;;
        --help) echo 'Usage: sudo build-rootfs.sh [--work-dir DIR] [--output FILE] [--cache-dir DIR]'; exit 0;;
        *) die "Unknown argument: $1";;
    esac
done
[[ $EUID == 0 ]] || die 'Run as root on a Linux host with mount namespace support'
for dep in debootstrap qemu-aarch64-static curl gpg awk grep chroot mount mountpoint umount tar xz sha256sum unshare realpath install cp rm sed env uname; do
    command -v "$dep" >/dev/null || die "Missing $dep (install debootstrap qemu-user-static binfmt-support curl gnupg xz-utils)"
done
[[ $suite =~ ^[a-z][a-z0-9-]*$ && $mirror == https://* ]] || die 'Use an HTTPS mirror and a plain suite name'
if [[ ${PH_BUILD_NAMESPACE:-0} != 1 ]]; then
    unshare --mount true || die 'CAP_SYS_ADMIN / mount namespaces unavailable; use a privileged Linux build host'
    exec unshare --mount --propagation private env PH_BUILD_NAMESPACE=1 "$0" --work-dir "$work" --output "$output" --cache-dir "$cache"
fi
work=$(realpath -m -- "$work"); cache=$(realpath -m -- "$cache"); output=$(realpath -m -- "$output")
[[ ! -e $work ]] || die "Work directory exists: $work (use a new directory; it is never deleted automatically)"
[[ $work != / && $work != /root && $cache != "$work"* && $output != "$work"/* ]] || die 'Unsafe or overlapping build paths'
if [[ $(uname -m) != aarch64 && $(uname -m) != arm64 ]]; then
    [[ -r /proc/sys/fs/binfmt_misc/qemu-aarch64 ]] && grep -q '^enabled' /proc/sys/fs/binfmt_misc/qemu-aarch64 || die 'Enable qemu-aarch64 binfmt first (sudo update-binfmts --enable qemu-aarch64)'
fi
mkdir -p "$work" "$cache/debootstrap" "$cache/archives/partial" "$(dirname "$output")"
mounts=()
mount_runtime_filesystems() {
    for point in proc sys dev dev/pts; do
        mkdir -p "$work/$point"
        if ! mountpoint -q "$work/$point"; then
            mount --bind "/$point" "$work/$point"
            mounts+=("$work/$point")
        fi
    done
}
cleanup() {
    local status=$?
    trap - EXIT INT TERM
    for ((i=${#mounts[@]}-1; i>=0; i--)); do
        if mountpoint -q "${mounts[i]}"; then umount "${mounts[i]}" || { log "Unmount failed: ${mounts[i]}" >&2; status=1; }; fi
    done
    if ((status)); then log "Build stopped; inspect $work/debootstrap/debootstrap.log and retained work directory" >&2; fi
    exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
key="$cache/parrotsec.asc"
keyring="$cache/parrotsec.gpg"
curl --fail --location --proto '=https' --tlsv1.2 --retry 3 "$key_url" -o "$key.tmp"
found=$(gpg --batch --with-colons --show-keys "$key.tmp" | awk -F: '$1=="fpr" {print $10; exit}')
[[ $found == "$key_fpr" ]] || die "Parrot archive key changed ($found); review and update the pinned fingerprint"
mv "$key.tmp" "$key"
gpg --batch --yes --dearmor --output "$keyring.tmp" "$key"
mv "$keyring.tmp" "$keyring"
log "Bootstrapping Parrot $suite ARM64 (signature verification enabled)"
debootstrap --arch=arm64 --foreign --variant=minbase --components=main,contrib,non-free,non-free-firmware \
    --include=ca-certificates,parrot-archive-keyring --keyring="$keyring" --cache-dir="$cache/debootstrap" \
    "$suite" "$work" "$mirror" /usr/share/debootstrap/scripts/sid
install -m 0755 "$(command -v qemu-aarch64-static)" "$work/usr/bin/qemu-aarch64-static"
mount_runtime_filesystems
chroot "$work" /debootstrap/debootstrap --second-stage
# The second stage cleans up its own /proc and /sys mounts; mount ours only after it returns.
for ((i=${#mounts[@]}-1; i>=0; i--)); do
    if mountpoint -q "${mounts[i]}"; then umount "${mounts[i]}"; fi
done
mounts=()
mount_runtime_filesystems
chroot "$work" /usr/bin/test -d /dev/fd || die 'Chroot /dev/fd unavailable after mounting /proc and /dev'
cp --dereference /etc/resolv.conf "$work/etc/resolv.conf"
install -m 0644 "$here/packages.list" "$work/tmp/parrothunter-packages.list"
install -m 0755 "$here/customize-chroot.sh" "$work/tmp/customize-chroot.sh"
install -m 0644 "$keyring" "$work/usr/share/keyrings/parrot-archive-keyring.gpg"
mount --bind "$cache/archives" "$work/var/cache/apt/archives"
mounts+=("$work/var/cache/apt/archives")
chroot "$work" /usr/bin/env PARROT_SUITE="$suite" PARROT_MIRROR="$mirror" /bin/bash /tmp/customize-chroot.sh
chroot "$work" /usr/bin/dpkg-query -W '-f=${binary:Package}\t${Version}\n' > "${output%.tar.xz}.packages.txt"
for ((i=${#mounts[@]}-1; i>=0; i--)); do umount "${mounts[i]}"; done
mounts=()
rm -f "$work/usr/bin/qemu-aarch64-static" "$work/tmp/customize-chroot.sh" "$work/tmp/parrothunter-packages.list"
log 'Creating rootfs archive (device nodes, caches and runtime files excluded)'
XZ_OPT="-T${XZ_THREADS:-2} -6" tar --numeric-owner --xattrs --acls --one-file-system \
    --exclude='./dev/*' --exclude='./proc/*' --exclude='./sys/*' --exclude='./run/*' --exclude='./tmp/*' \
    --exclude='./var/cache/apt/archives/*' --exclude='./var/lib/apt/lists/*' \
    -C "$work" -cJf "$output.tmp" .
mv "$output.tmp" "$output"
(cd "$(dirname "$output")" && sha256sum "$(basename "$output")" > "$(basename "$output").sha256")
log "Built $output; package inventory and SHA-256 written alongside it"
