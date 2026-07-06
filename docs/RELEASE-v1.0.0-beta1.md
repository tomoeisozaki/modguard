# ModGuard v1.0.0-beta1

**First public beta.** ModGuard is an on-device security scanner for root modules — think
"Play Protect" for APatch / Magisk / KernelSU. It scans a module `.zip` before you flash it,
gives a **CLEAN / WARNING / DANGER** verdict, and can keep watching installed modules for tampering.

> ⚠️ **Beta — tested on APatch only.** Magisk and KernelSU are designed to be supported (module
> layout, BusyBox paths, env detection are handled) but have **not been verified on real devices yet**.
> Treat verdicts as an *extra layer of defense*, not a guarantee.

## Highlights

- 🔍 **Pre-install scan + gate** — explainable findings (file, line, snippet, reason). CLEAN installs,
  WARNING asks to confirm, **DANGER is blocked unless you override with fingerprint / device PIN**.
- 🧬 **Static payload de-obfuscation** — hidden `base64`, `base64+gzip`, and hex payloads are **decoded
  as data (never executed)** and re-scanned, so a concealed `wget … | sh` is revealed, scored, and the
  decoded plaintext is shown to you.
- 🛡️ **Realtime guard (root module)** — a lightweight `inotifyd` service that re-scans a module the
  moment it changes. Per-fingerprint cache = unchanged modules aren't re-scanned; updated ones are,
  automatically. Near-zero idle battery cost (no polling daemon).
- 🧪 **VirusTotal, hash-first** — sends the SHA-256 first; results are **cached for offline** use.
  Public-API limits (4/min, 500/day) enforced automatically. Set the key in-app; it's synced to the
  module via root.
- 💾 **Offline antivirus database** — local hash blocklist + regex signatures, extendable from any
  source (MalwareBazaar, ThreatFox, MalShare, Koodous, …).
- 🔕 **Ignore list + Warnings screen** — mark a module safe to stop repeat notifications (keyed by
  fingerprint, so an update re-arms it). Dedicated screen for dangerous vs. ignored modules.
- 🖥️ **CLI + recovery** — same engine as a Termux-runnable JAR; pure-shell scanner for OrangeFox.

## Downloads

| File | Purpose |
|------|---------|
| `ModGuard-1.0.0-beta1.apk` | The app (signed). Install this. |
| `modguard-apatch.zip` | Optional realtime guard module — flash in APatch Manager. |
| `modguard-cli.jar` | Optional CLI for Termux/desktop (`java -jar modguard-cli.jar <zip>`). |

### SHA-256
```
7fd77db48699fce7310b57107b2d91be0d81bec8a1204ba06b93b55847374fd5  ModGuard-1.0.0-beta1.apk
e84417aff42287b39063a8bdc0730c1e2aba98a0d7412cc9c55189d9ade5f2ef  modguard-apatch.zip
9c181556a33715d1beda00dddfc645fa1d4d9963f90c59193c1d489e519682e1  modguard-cli.jar
```

## Install

```bash
adb install ModGuard-1.0.0-beta1.apk
```
If you had a **debug** build installed, uninstall it first (different signature). Beta-to-beta updates
install over each other. For the realtime guard, flash `modguard-apatch.zip` in APatch Manager and
reboot, then set your VirusTotal key in **Settings → VirusTotal**.

**Requirements:** Android 8.0+ (API 26) with root (APatch tested). Realtime module needs BusyBox
`inotifyd` + `sha256sum` (provided by APatch/Magisk/KSU + toybox).

## Known limitations

- Only **APatch** has been tested on-device. Magisk/KernelSU: feedback wanted.
- Realtime `inotifyd` watching, live VirusTotal calls, and `am broadcast → notification` are
  implemented and unit/shell-tested, but **not yet verified on hardware** across all environments.
- Static analysis is **rule-based**: expect some false positives, and genuinely encrypted payloads
  (needing a key) can't be decoded — they're flagged as "binary/encrypted" instead.
- `minifyEnabled` is off in this beta (larger APK, safer reflection).

## Feedback

Bug reports and Magisk/KernelSU compatibility results are very welcome — see `CONTRIBUTING.md`.
Handy to include:
```sh
su -c 'sh /data/adb/modules/modguard/scan.sh status'
```

Not a warranty — use judgment before flashing root modules. Released under MIT.
