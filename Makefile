SHELL := /usr/bin/env bash
.DEFAULT_GOAL := help
ROOT := $(CURDIR)
ANDROID := $(ROOT)/android-suite
SUDO := $(shell if [ "$$(id -u)" = 0 ]; then echo; else echo sudo; fi)

.PHONY: help check-shell test bootanimation module android rootfs

help:
	@printf '%s\n' 'ParrotHunter targets:' \
	  '  make check-shell   bash -n all .sh files; sh -n Android runtime launchers' \
	  '  make test          animation and Python validation tests' \
	  '  make bootanimation build/store-mode ZIP at 1080x2400 30 FPS' \
	  '  make module        package the boot animation and Magisk helpers' \
	  '  make android       run Android unit tests and assemble the debug APK' \
	  '  make rootfs        build the signed Parrot ARM64 rootfs (root + QEMU required)'

check-shell:
	@set -euo pipefail; count=0; while IFS= read -r -d '' file; do bash -n "$$file"; count=$$((count+1)); done < <(find bootanimation rootfs-builder kernel-patches magisk-module scripts -name '*.sh' -type f -print0); echo "bash -n passed: $$count project scripts"; \
	for file in chroot-scripts/parrot-* magisk-module/post-fs-data.sh magisk-module/service.sh; do sh -n "$$file"; done; echo 'sh -n passed: Android runtime launchers'

test:
	python3 -m unittest discover -s bootanimation -p 'test_*.py' -v

bootanimation:
	./bootanimation/build-bootanimation.sh --res "$${RES:-1080x2400}" --fps "$${FPS:-30}" --output magisk-module/system/media/bootanimation.zip

module: bootanimation
	./scripts/build-module.sh

android:
	cd "$(ANDROID)" && ./gradlew --no-daemon testDebugUnitTest assembleDebug

rootfs:
	$(SUDO) ./rootfs-builder/build-rootfs.sh
