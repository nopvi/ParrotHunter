# DEX & Payload Manager

The manager accepts files from ParrotHunter's private app directory, reports
type/size/ZIP entries and SHA-256, then asks for confirmation before invoking
`su` or `parrot-boot --exec`. `.dex`/`.jar` use `dalvikvm` when the runtime
provides it; scripts use `sh`. APKs are inspected but installation belongs to
the Android package installer in Parrot Store. A path must remain under the
private directory and file/archive limits are enforced. This module does not
download payloads or bundle secrets.
