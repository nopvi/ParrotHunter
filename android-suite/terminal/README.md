# ParrotHunter terminal

This module vendors MikasaLinuxVX's native Termux-derived VT/ANSI terminal
emulator and Canvas renderer under `vendor/`, preserving original source headers.
Its PTY, JNI and Android terminal implementation is credited and licensed in
`../../third_party/mikasa/` and module manifests. The app adapter selects
`parrot-boot --shell` after root confirms the Parrot chroot is mounted and
otherwise opens an Android system shell. Terminal environment includes explicit
HOME, TERM, LANG and PATH. Chroot entry goes through the audited helper; root
shell, PTY and chroot are only available on compatible rooted devices.

Upstream: https://github.com/nopvi/MikasaLinuxVX (GPL-3.0-only).
Original revision: `6fdd4a0117260b9bb20d9103ffddf2be7f52a18a`.
