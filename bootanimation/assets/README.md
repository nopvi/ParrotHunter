Put same-resolution PNGs in `part0/` (intro, played once) and `part1/`
(loop, played until Android finishes booting). Filenames sort lexically.

```sh
./bootanimation/build-bootanimation.sh --frames bootanimation/assets --res 1080x2400 --fps 30
```

Without `--frames`, the builder renders original geometric cyan/teal frames
with Parrot OS / ParrotHunter wordmarks. No third-party logo is bundled.
The descriptor resolution must match every supplied PNG; mismatches fail the build.
