# Parrot Store

The built-in catalog installs APT packages inside the running Parrot rootfs;
APT validates repository signatures. Custom manifests use schema version 1:

```json
{"version":1,"items":[{"id":"example","name":"Example","kind":"file",
"description":"Verified file","url":"https://downloads.example/item.bin",
"sha256":"<64 lowercase hexadecimal characters>"}]}
```

`apk`, `rootfs`, and `file` items require HTTPS plus a SHA-256 value. The user
must trust the catalog publisher; an untrusted publisher can substitute both a
URL and its digest. Catalog redirects, credentials, nonstandard ports, unsafe
IDs, oversized downloads/manifests, length mismatches, and digest mismatches
are rejected. Each download runs on a single worker queue and is removed on
failure. Rootfs tar.xz downloads are scanned before installation for traversal,
links, duplicate entries, special files and expansion limits. Install refuses
to replace an existing rootfs. Android package installation uses the platform
package installer and its user approval flow; enable “install unknown apps” in
Android settings first. Keep release/catalog signing keys outside this APK.
