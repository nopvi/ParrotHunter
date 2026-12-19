# ParrotHunter

ParrotHunter is an Android-rooted Parrot OS ARM64 chroot toolkit. It combines
a repository-verified rootfs builder; a systemless Magisk/KernelSU module; an
Android dashboard, terminal, store and DEX/payload manager; device kernel
configuration fragments; and a Parrot OS themed Android boot animation.

## Layout

| Path | Purpose |
|---|---|
| `rootfs-builder/` | Build `build/parrothunter-rootfs-arm64.tar.xz` from Parrot Echo using debootstrap and QEMU. |
| `chroot-scripts/` | Mount ledger, shell entry, KeX/VNC, HID configfs and Wi-Fi helpers. |
| `magisk-module/` | Module metadata, boot animation and root launchers. |
| `bootanimation/` | Resolution/FPS aware PNG and store-mode ZIP builder. |
| `kernel-patches/` | Device kernel config fragment and idempotent patch merger. |
| `android-suite/` | Gradle project: dashboard, Mikasa terminal adapter, Parrot Store and DEX manager. |
| `.github/workflows/` | ARM64 rootfs and Android/module/boot animation CI artifacts. |

## Build

Host requirements: Linux, Bash, Python 3 with Pillow, `zip`, `xz`, `gpg`,
`debootstrap`, `qemu-user-static`, Android SDK 35, Android build tools 35.0.0,
NDK 27.2.12479018 and JDK 17 or 21.

```sh
make check-shell
make test
make bootanimation                 # 1080x2400 at 30 FPS
make module                        # build/parrothunter-magisk.zip
cd android-suite && ./gradlew testDebugUnitTest assembleDebug
cd ..
sudo make rootfs                   # build/parrothunter-rootfs-arm64.tar.xz
```

Override animation dimensions with `RES=1440x3200 FPS=30 make bootanimation`.
Custom frames go under `bootanimation/assets/part0` and `part1`; see its README.
The builder validates every PNG and every ZIP entry, and rejects compressed
entries. `make module` includes the generated ZIP at
`system/media/bootanimation.zip` and the Magisk installer bootstrap.

GitHub Actions builds the rootfs in its own Linux VM job, separately from the
Android SDK build, and publishes the verified tarball as a 14-day artifact.
This workspace container denies mount namespaces, so the rootfs build requires
that VM job or another Linux host with `CAP_SYS_ADMIN`.

The rootfs build uses Parrot's HTTPS repository and checks the Parrot archive
key fingerprint before bootstrapping. It caches debootstrap and APT archives
under `build/apt-cache`, writes a package inventory and SHA-256 sidecar, and
does not include the rootfs in GitHub source or the Magisk ZIP.

## Install and use

1. Build and install `build/parrothunter-magisk.zip` in Magisk or KernelSU.
2. Install the verified rootfs archive from Parrot Store, or extract it only
   after checking its sidecar SHA-256.
3. Open ParrotHunter, inspect root/module status and start the chroot.
4. Open Terminal. It selects `parrot-boot --shell` when the chroot is mounted;
   otherwise it opens an Android root shell, or an app shell if root is denied.
   HOME, TERM, LANG and PATH are set explicitly in both modes.
5. Set a VNC password with `parrot-kex passwd`, then use `parrot-kex start`.
   KeX listens on `127.0.0.1:5901`.

On a rooted shell, the same helpers are available as:

```sh
su -mm -c 'parrot-boot --mount'   # Magisk; use su -c on KernelSU if needed
su -mm -c 'parrot-boot --shell'
su -mm -c 'parrot-kex status'
su -mm -c 'parrot-kill'
```

The mount ledger is `/data/adb/parrothunter/mounts`; the default rootfs is
`/data/local/parrothunter`. `parrot-kill` refuses lazy or forced unmounts and
keeps any busy mount in the ledger for a later retry.

The HID helper sends explicit 8-byte keyboard reports through a configfs HID
gadget. It requires `--confirm` and refuses to detach an Android-owned USB
controller. The Wi-Fi helper reports driver capabilities and changes an
external adapter's monitor/managed mode only after confirmation. Injection is
hardware and driver dependent; the kernel fragment does not claim support that
the device does not expose.

## Rootfs configuration

`rootfs-builder/packages.list` includes Nmap, TShark, Aircrack-ng, Metasploit,
sqlmap, Python, networking utilities, XFCE and TigerVNC. The chroot setup adds
the signed Parrot Echo repository, DNS, a locked non-root `parrot` user, XFCE
startup and `/sdcard`/Downloads links. Change package selection by editing the
list before a build; do not install a rootfs over an existing one.

## Kernel integration

Use the exact device kernel and vendor defconfig:

```sh
./kernel-patches/apply-patches.sh \
  --kernel-dir ../device-kernel \
  --defconfig arch/arm64/configs/vendor/device_defconfig
```

The script applies idempotent config-fragment patches into a separate output
directory and runs `olddefconfig`. Review adjusted symbols, firmware, module
signing, USB role switching and SELinux policy before building a device image.
Read `kernel-patches/README.md` for 4.14, 4.19, 5.4, 5.10 and GKI notes.

## Store manifests

Parrot Store has a local catalog and accepts a version 1 HTTPS JSON manifest.
APT entries use Parrot's signed repository. APK, rootfs and file entries need
an HTTPS URL and lowercase 64-character SHA-256. Downloads reject redirects,
credentials, custom ports, oversized content, length mismatches and digest
failures. Rootfs archives are scanned for traversal, unsafe links, duplicate
entries and special files before atomic installation. See
`android-suite/store/README.md` for the manifest shape.

## Attribution and licenses

ParrotHunter keeps the original GPL-3.0-only license and notices from
[MikasaLinuxVX](https://github.com/nopvi/MikasaLinuxVX). Its terminal emulator,
Canvas renderer, JNI PTY code, source headers and third-party license notices
are retained under `android-suite/terminal/vendor/` and `third_party/mikasa/`.
The vendored upstream revision is recorded in
`android-suite/terminal/README.md`. See `NOTICE.md`, `LICENSE` and
`third_party/mikasa/NOTICE.md` for ownership and license details.
