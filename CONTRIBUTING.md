# Contributing to ModGuard

Thanks for your interest! ModGuard is an early **beta**, so bug reports, device‑compatibility
results (especially **Magisk / KernelSU**, which are untested), and new detection rules are all
very welcome.

## Getting started

```bash
git clone <your-fork-url>
cd Android
./gradlew :core:test          # fast, no device needed
./gradlew :app:assembleDebug  # build the app
```

Requirements: **JDK 17**, Android SDK (compileSdk 35). The Gradle **wrapper** is committed — always
use `./gradlew`, not a system Gradle.

## Project layout (where things live)

- `core/` — pure‑JVM detection engine (no Android deps). Rules, scanner, payload decoder, VT client.
  **Most detection logic belongs here** so the app, CLI, and tests all share it.
- `app/` — Android UI (Compose) + root/Android glue (`root/`, `monitor/`, `data/`, `vt/`).
- `cli/` — command‑line front‑end over `:core`.
- `apatch-module/` — the root module (`scan.sh` mirrors a subset of the rules in POSIX shell).

## How to add a detection rule

1. Add a `Rule` implementation in `core/.../rules/` (see `BuiltinRules.kt` for examples). Give it a
   stable `id`, a plain‑language `title`/`explanation` (Indonesian, matching existing UI text), a
   `severity`, and a default `weight`.
2. Register it in `BUILTIN_RULES`.
3. Add unit tests in `core/src/test/...` with **both** a positive and a negative case.
4. If it should also work in the root module's offline scanner, add the equivalent pattern to
   `apatch-module/scan.sh` (`mg_static_score`).
5. Run `./gradlew :core:test`.

Prefer extending the **offline signature database** (regex, no code change) when a rule is just a
pattern — see [`apatch-module/DATABASE.md`](apatch-module/DATABASE.md).

## ⚠️ Invariants — do not break

- **Canonical fingerprint.** The app (`InstalledModulesRepository`) and the module
  (`apatch-module/scan.sh` → `mg_fingerprint`) must compute the **same** value:
  `SHA‑256( sortByPath("<relpath>:<filehash>\n").join("") )`, over the **same file set** — both
  exclude volatile manager / magic‑mount files (`isVolatilePath` ↔ `mg_is_volatile`: `disable`,
  `remove`, `skip_mount`, `update`, `verified`, `.core/**`, `.rmlist`, `.wh.*`, `*.log`). The ignore
  list matches across app↔module by this value, so if you change either the algorithm **or** the
  exclusion list, change **both** and verify they still produce identical hashes.
- **Never execute module payloads.** De‑obfuscation must only *decode* data. No `sh`, no `eval`,
  no sandbox execution of scanned content.
- **Keep `:core` Android‑free.** No `android.*` imports in `core/`.

## Style & tests

- Kotlin official style (`kotlin.code.style=official`). Match the surrounding code.
- Run `./gradlew build` (compiles debug+release, lint, tests) before opening a PR.
- New behavior in `:core` needs unit tests. UI‑only or shell‑only changes should say how you tested
  them (device / emulator / local shell with `MG_MODULES_DIR`, `MG_DATA`, `MG_VT_DISABLE=1`).

## Reporting device compatibility

Especially useful right now: does the realtime module work on **Magisk / KernelSU**? Please include
your root solution + version, and the output of:

```sh
su -c 'sh /data/adb/modules/modguard/scan.sh status'
su -c 'ps -A | grep inotifyd'
```

## Security issues

If you find a way to make ModGuard **execute** scanned content, mis‑classify obviously malicious
modules, or leak the stored API key, please report it privately rather than opening a public issue.

## License

By contributing, you agree your contributions are licensed under the project's [MIT License](LICENSE).
