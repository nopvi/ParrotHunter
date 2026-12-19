# Module packaging

`make module` builds the animation and creates `build/parrothunter-magisk.zip`
with `system/media/bootanimation.zip` and the chroot helpers. Install that ZIP
from Magisk/KernelSU, then reboot to activate its systemless mounts.
The rootfs is deliberately not inside the module ZIP.

`customize.sh` checks every local ZIP entry uses store-mode, backs up existing
animations under `/data/adb/parrothunter/backups/`, and applies root:root / 0644
permissions. It never writes to `/system`, `/product`, or `/my_product`.
If `/product/media/bootanimation.zip` exists, a standard `system/product/media`
overlay is included during installation. OEMs using `/my_product/media` require
a device-supported overlay/bind mapping; consult that ROM's module integration
before enabling an overlay. Do not remount dynamic partitions writable.
Some ROMs use a proprietary animation format rather than an Android ZIP.

Disabling/removing the module restores the underlying animation automatically;
backups are retained. The module does not disable SELinux, acquire a USB controller,
start KeX, or mount a rootfs during boot. No `sepolicy.rule` bypasses are bundled.
