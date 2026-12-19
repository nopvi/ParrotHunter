The module installs these scripts and required BusyBox applet links in the root
manager's mount namespace. Use `su -mm -c 'parrot-boot --mount'` on Magisk;
KernelSU generally uses `su -c`.

- Rootfs: `/data/local/parrothunter`; state/owned-mount ledger: `/data/adb/parrothunter`.
- `parrot-boot --shell` opens a `parrot` user shell, mounting first.
  `--exec COMMAND ARG...` executes as chroot root. `--status` never mounts.
- `parrot-kex passwd` asks interactively for a VNC password. Then `start`,
  `status`, or `stop`; use a VNC client on `127.0.0.1:5901`.
- Close terminals and stop KeX before `parrot-kill`. Busy mounts stay mounted;
  there is no force/lazy unmount or blanket process killing.
- `parrot-hid` accepts binary **8-byte boot-keyboard reports**, not DuckyScript.
  Device setup and sending require `--confirm`. It refuses to steal a bound
  Android UDC. Disable Android USB functions using your device's supported
  controls before enabling it; reconnect those controls after disabling HID.
  VID/PID defaults are for local testing; use assigned IDs for distributed hardware.
- `parrot-wifi monitor wlan1 --confirm` changes an external adapter's type.
  `capabilities` reports driver support; injection is not inferred from a config flag.

`PARROT_ROOT`, `PARROT_STATE`, `PARROT_DNS1`, `PARROT_DNS2`, and
`PARROT_KEX_GEOMETRY` can override defaults for manual use. DNS defaults to
Cloudflare/Quad9; set it explicitly if your network requires different resolvers.
All runtime scripts use Android's shell with `pipefail`; no Android Bash install is needed.
