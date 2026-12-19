#!/usr/bin/env bash
set -euo pipefail
log() { printf '[customize] %s\n' "$*"; }
[[ $EUID == 0 && -f /tmp/parrothunter-packages.list ]] || { log 'Run inside the builder chroot' >&2; exit 1; }
for dep in apt-get debconf-set-selections useradd passwd install chmod ln chown mkdir; do
    command -v "$dep" >/dev/null || { log "Missing $dep" >&2; exit 1; }
done
suite=${PARROT_SUITE:-echo} mirror=${PARROT_MIRROR:-https://deb.parrot.sh/parrot}
[[ $suite =~ ^[a-z][a-z0-9-]*$ && $mirror == https://* && $mirror != *[$'\n\r ']* ]] || exit 1
export DEBIAN_FRONTEND=noninteractive
printf 'deb [signed-by=/usr/share/keyrings/parrot-archive-keyring.gpg] %s %s main contrib non-free non-free-firmware\n' "$mirror" "$suite" > /etc/apt/sources.list.d/parrot.list
: > /etc/apt/sources.list
printf '#!/bin/sh\nexit 101\n' > /usr/sbin/policy-rc.d
chmod 0755 /usr/sbin/policy-rc.d
trap 'rm -f /usr/sbin/policy-rc.d' EXIT
printf 'wireshark-common wireshark-common/install-setuid boolean false\n' | debconf-set-selections
apt-get update
mapfile -t packages < <(sed -e 's/#.*//' -e '/^[[:space:]]*$/d' /tmp/parrothunter-packages.list)
((${#packages[@]})) || { log 'Empty package list' >&2; exit 1; }
apt-get install --yes --no-install-recommends "${packages[@]}"
command -v locale-gen >/dev/null || { log 'The locales package did not install locale-gen' >&2; exit 1; }
printf 'nameserver 1.1.1.1\nnameserver 9.9.9.9\n' > /etc/resolv.conf
printf 'en_US.UTF-8 UTF-8\n' > /etc/locale.gen
locale-gen
printf 'LANG=en_US.UTF-8\n' > /etc/default/locale
id parrot >/dev/null 2>&1 || useradd --create-home --shell /bin/bash --groups sudo parrot
passwd --lock parrot
passwd --lock root
install -d -o parrot -g parrot -m 0700 /home/parrot/.vnc
cat > /home/parrot/.vnc/xstartup <<'EOF'
#!/bin/bash
set -euo pipefail
unset SESSION_MANAGER DBUS_SESSION_BUS_ADDRESS
export XDG_RUNTIME_DIR="${HOME}/.cache/runtime"
mkdir -p "$XDG_RUNTIME_DIR"
chmod 0700 "$XDG_RUNTIME_DIR"
exec dbus-run-session -- startxfce4
EOF
chmod 0755 /home/parrot/.vnc/xstartup
chown -R parrot:parrot /home/parrot/.vnc
mkdir -p /sdcard /storage /data/local/tmp /etc/parrothunter
ln -sfn /sdcard /home/parrot/storage
ln -sfn /sdcard/Download /home/parrot/Downloads
chown -h parrot:parrot /home/parrot/storage /home/parrot/Downloads
printf 'parrothunter\n' > /etc/hostname
printf '127.0.0.1 localhost parrothunter\n::1 localhost ip6-localhost\n' > /etc/hosts
printf 'ParrotHunter / Parrot %s ARM64\n' "$suite" > /etc/motd
printf '%s\n' "$suite" > /etc/parrothunter/release
: > /etc/machine-id
log 'Configured locked accounts, XFCE and localhost-only KeX support; set a VNC password with parrot-kex passwd'
