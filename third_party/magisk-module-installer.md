# Magisk installer bootstrap

`META-INF/com/google/android/update-binary` follows the Magisk module installer
bootstrap from https://github.com/topjohnwu/Magisk/blob/master/scripts/module_installer.sh
(accessed 2026-12-19). It delegates extraction, permissions and `customize.sh`
to the installed Magisk `util_functions.sh`; no Magisk binary is bundled.
Magisk is GPL-3.0. The corresponding KernelSU module ZIP can be installed with
KernelSU Manager's ZIP installer when it supports the standard Magisk module format.
