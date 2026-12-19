# Device kernel integration

```sh
./kernel-patches/apply-patches.sh --kernel-dir ../device-kernel \
  --defconfig arch/arm64/configs/vendor/device_defconfig
```

Start with the **exact device/vendor kernel, defconfig and toolchain**. The
script applies two real, idempotent configuration-fragment patches and merges
them into a separate output directory. It never resets the source or flashes a
boot image. Existing output configs are backed up. Unsupported/dependency-adjusted
symbols are printed after `olddefconfig`.

| Kernel | Integration notes |
|---|---|
| 4.14 / 4.19 | ATH9K HTC and USB HID exist upstream; mt76/SDR availability depends on vendor backports. |
| 5.4 / 5.10 | Most fragments are upstream; verify USB role switching, firmware and SELinux access. |
| GKI | Keep the signed GKI ABI intact. Build permitted external modules against matching headers, module signing policy and vendor symbol lists; a fragment cannot bypass those requirements. |

`01-wifi-injection.patch` enables upstream mac80211 monitor/radiotap transmit
paths for external adapters. It is **not** a fabricated cross-kernel driver fix:
fullmac/internal Wi-Fi drivers may not support monitor or injection. RTL8812AU/
88XXAU symbols require a separately licensed, kernel-matched external driver;
none is silently downloaded. Install the adapter's firmware too.

`02-usb-hid-configfs.patch` enables upstream HID/NCM functions. Android's USB HAL
usually owns the UDC. `parrot-hid` will not detach an existing gadget.
Never enable the legacy NCM gadget at the same time as Android's configfs gadget.
SDR options cover Airspy, HackRF and MSI2500; userspace libraries are separate.
Namespaces alone do not provide container isolation from a rooted Android host.

No kernel binaries or hardware validation are claimed. A device source tree was
not supplied; compile, boot and test against your device before distributing images.
