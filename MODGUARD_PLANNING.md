# ModGuard — Root Module Security Scanner

> **Planning & Execution Brief untuk Claude Code**
> Target root tool utama: **APatch** (kompatibel Magisk & KernelSU)
> Author: Tomoe · Status: MVP planning · Versi dokumen: v1.0

---

## 0. Cara Pakai Dokumen Ini

Dokumen ini adalah **executor brief** untuk Claude Code. Kerjakan **per fase, jangan lompat**. Setiap fase punya:
- **Deliverable** — apa yang harus jadi
- **Acceptance criteria** — cara tahu fase itu selesai & benar
- **Catatan teknis** — hal spesifik APatch yang wajib dipatuhi

Setelah tiap fase, **stop dan minta Tomoe test di device dulu** sebelum lanjut. Jangan tulis semua kode sekaligus.

---

## 1. Ringkasan Produk

**Masalah:** Ekosistem modul root (APatch/Magisk/KernelSU) belum punya tool vetting keamanan. Maintainer bisa upload modul langsung tanpa review, dan modul jalan dengan hak akses root penuh (script `post-fs-data.sh`, `service.sh`, dll dieksekusi sebagai root saat boot). Tidak ada "Play Protect" untuk modul.

**Solusi:** App Android + komponen pendukung yang:
1. **Sebelum install** — scan file `.zip` modul secara statis, beri verdict (Aman / Warning / Berbahaya)
2. **Sesudah install** — pantau modul terpasang, deteksi perubahan mencurigakan (baseline + diff)
3. **Enrichment** — cek reputasi via VirusTotal Public API (opsional, hemat kuota)

**Prinsip desain non-negotiable:**
- **Ringan** — tidak ada daemon polling yang boros baterai. Monitoring pakai event-driven (FileObserver / inotify) + scan on-demand, bukan loop terus-menerus.
- **On-device** — analisis statis jalan lokal, tidak kirim isi modul ke server kecuali user setuju (VT hanya kirim hash dulu).
- **Fail-safe** — kalau ragu, tampilkan warning, jangan diam-diam loloskan.

---

## 2. Verdict Model (logika inti)

Setiap modul discan menghasilkan **skor risiko** dan salah satu dari 3 verdict:

| Verdict | Warna | Aksi |
|---------|-------|------|
| **CLEAN** | Hijau | Boleh lanjut install |
| **WARNING** | Kuning | Tampilkan detail temuan → user pilih *Lanjut* atau *Batal* |
| **DANGER** | Merah | Install **ditolak** (user harus override manual lewat setting tersembunyi kalau benar-benar mau) |

Skor dihitung dari **rule-based detection** (lihat Fase 2). Contoh pembobotan:
- Script download dari URL eksternal saat boot → +40 (tinggi)
- Base64/obfuscated payload yang di-decode saat runtime → +50
- Menambah binary baru ke `system/bin` atau `system/xbin` → +25
- `module.prop` tidak lengkap / author kosong → +10
- Minta akses ke path sensitif (`/data/data`, keystore) → +30
- Modul dari repo resmi + hash dikenal bersih di VT → −30

Threshold (bisa dikonfigurasi): `<30 = CLEAN`, `30–69 = WARNING`, `>=70 = DANGER`.

---

## 3. Arsitektur (3 komponen, sesuai jawaban Tomoe)

```
┌─────────────────────────────────────────────────────────┐
│  ModGuard App (Kotlin, native, punya UI)  ← KOMPONEN INTI │
│  - File picker: user pilih .zip modul                     │
│  - Scan engine (static analysis) berjalan di sini         │
│  - Verdict UI + tombol Lanjut/Batal                       │
│  - Baseline & diff viewer                                 │
│  - Settings (threshold, VT api key, dll)                  │
└───────────────┬─────────────────────────────────────────┘
                │ share core logic (Kotlin module :core)
    ┌───────────┴───────────┬─────────────────────────────┐
    ▼                       ▼                             ▼
┌─────────────┐   ┌──────────────────┐        ┌────────────────────┐
│ CLI (Termux)│   │ APatch Module     │        │ OrangeFox (recovery)│
│ scan.sh +   │   │ (background guard)│        │ script cadangan     │
│ python/kt   │   │ boot-completed.sh │        │ scan sebelum boot   │
└─────────────┘   └──────────────────┘        └────────────────────┘
```

**Strategi berbagi kode:** Logika scan (parsing zip, rule engine, hashing) ditulis sekali di modul Gradle `:core` (Kotlin murni, tanpa dependency Android). Lalu:
- App meng-import `:core`
- CLI Termux: compile `:core` jadi JAR yang dijalankan dengan `dalvikvm`/`app_process`, ATAU port rule-nya ke script shell/python ringan untuk portabilitas
- APatch module: panggil binary/script hasil `:core` dari `boot-completed.sh`

> **Keputusan penting untuk Claude Code:** MVP fokus ke **App Kotlin dulu** (komponen inti). CLI, APatch module, dan OrangeFox adalah *wrapper tipis* di atas `:core` yang dikerjakan setelah app jadi. Jangan bangun keempatnya paralel.

---

## 4. Detail Teknis APatch (WAJIB dipatuhi)

Ini fakta teknis APatch yang akurat — kode harus mengikuti ini, bukan asumsi Magisk lama:

- **Lokasi modul terpasang:** `/data/adb/modules/<MODID>/`
- **Struktur modul zip:** `module.prop` (wajib), folder `system/` (di-overlay via OverlayFS), script opsional: `customize.sh` (saat install), `post-fs-data.sh`, `post-mount.sh`, `service.sh`, `boot-completed.sh`, `uninstall.sh`
- **Status flags (file penanda):** `disable`, `remove`, `skip_mount`
- **BusyBox APatch:** `/data/adb/ap/bin/busybox` (BEDA dari Magisk `/data/adb/magisk/busybox` dan KSU `/data/adb/ksu/bin/busybox`)
- **Deteksi environment saat runtime:** env var `APATCH=true` (Magisk pakai `MAGISK`, KSU pakai `KSU`). Script guard harus cek ini agar path BusyBox benar.
- **Semua script jalan di ASH Standalone Mode** (`ASH_STANDALONE=1`)
- **APatch punya WebUI bridge:** kalau modul punya folder `webroot/`, APatch Manager kasih tombol WebUI. Ada JS interface: `exec(cmd)`, `spawn(...)`, `toast(msg)`, `listPackages(type)`. **Ini bisa jadi jalur distribusi ModGuard sebagai APatch module dengan UI berbasis web** — pertimbangkan untuk komponen "APatch module".
- **APatch juga punya Lua modules** (`<MODID>.lua`) dan **KPM** (kernel patch module) — di luar scope MVP, catat saja.
- **`MODDIR=${0%/*}`** untuk dapat base path modul di script (jangan hardcode).

> Akses ke `/data/adb/modules/` **butuh root**. App ModGuard harus request akses root lewat APatch (mirip cara app minta `su`). Untuk baseline/diff, app menjalankan perintah baca via shell root.

---

## 5. Fase Pengerjaan

### FASE 0 — Setup & Skeleton
**Deliverable:**
- Project Android (Kotlin, Jetpack Compose untuk UI) dengan struktur multi-module: `:app` dan `:core`
- `:core` = Kotlin library murni (JVM), zero Android dependency
- Gradle version catalog, min SDK 26 (Android 8.0), target SDK terbaru
- Struktur package: `dev.recovdot.modguard.core.scanner`, `.rules`, `.model`, `.vt`
- README + skema data class `ScanResult`, `Finding`, `Verdict`, `ModuleInfo`

**Acceptance criteria:**
- `./gradlew build` sukses
- App kosong bisa di-install & buka di device APatch Tomoe
- `:core` bisa di-unit-test terpisah (JUnit) tanpa emulator

**Catatan:** Belum sentuh root apa pun di fase ini. Murni scaffolding.

---

### FASE 1 — Static Scan Engine (parsing zip) · PRIORITAS #2 Tomoe
**Deliverable (semua di `:core`, testable tanpa Android):**
- `ZipModuleReader` — buka `.zip`, ekstrak ke memori/temp, list semua entry
- Parser `module.prop` → `ModuleInfo(id, name, version, versionCode, author, description)`
- Extractor script: ambil isi `customize.sh`, `post-fs-data.sh`, `post-mount.sh`, `service.sh`, `boot-completed.sh`, `uninstall.sh`
- Inventaris file: daftar semua file + ukuran + apakah ada binary baru di `system/bin`, `system/xbin`, `system/lib*`
- Hash SHA-256 seluruh zip + per-file hash

**Acceptance criteria:**
- Unit test dengan 3 zip sample: (a) modul bersih (misal hosts adblocker sederhana), (b) modul dengan script download eksternal, (c) modul rusak/tidak valid
- Parser tidak crash pada zip malformed (return `ScanResult.error`)
- Semua isi script berhasil diekstrak sebagai string untuk dianalisis Fase 2

**Catatan:** Zip modul umumnya kecil (KB–MB), aman diproses in-memory. Batasi max size (misal 100MB) untuk jaga-jaga zip bomb.

---

### FASE 2 — Rule Engine (deteksi pola berbahaya) · INTI DETEKSI
**Deliverable:**
- Interface `Rule { fun evaluate(context: ScanContext): List<Finding> }`
- Registry rule yang bisa di-enable/disable + bobot dikonfigurasi
- Rule set awal (minimal ini):

| Rule ID | Deteksi | Bobot default | Severity |
|---------|---------|---------------|----------|
| `NET_FETCH_ON_BOOT` | `curl`/`wget`/`busybox wget` ke URL di script boot | 40 | HIGH |
| `OBFUSCATED_PAYLOAD` | string base64 panjang yang di-`base64 -d`/`eval` saat runtime | 50 | HIGH |
| `NEW_SYSTEM_BINARY` | binary baru di `system/bin`, `system/xbin` | 25 | MEDIUM |
| `SENSITIVE_PATH_ACCESS` | akses `/data/data/*`, keystore, `/data/adb/*` milik tool lain | 30 | HIGH |
| `PROP_INCOMPLETE` | `module.prop` tanpa author / id mencurigakan | 10 | LOW |
| `SUSPICIOUS_SHELL` | `chmod 777`, `dd` ke partisi, `mount -o remount rw /system` | 20 | MEDIUM |
| `EXTERNAL_APK_INSTALL` | `pm install`, download apk lalu install | 45 | HIGH |
| `CRON_PERSISTENCE` | tambah cronjob / init.d persistence di luar lifecycle modul | 25 | MEDIUM |
| `KNOWN_GOOD` | hash cocok dengan allowlist lokal / VT bersih | −30 | (pengurang) |

- `ScoreCalculator` → jumlahkan bobot, klamp 0–100, map ke `Verdict`
- Rule pakai regex + heuristik sederhana. **JANGAN pakai ML di MVP** — rule-based dulu.

**Acceptance criteria:**
- Tiap rule punya unit test sendiri (positif & negatif case)
- Modul bersih → CLEAN, modul dengan `wget|base64 -d|sh` → DANGER
- False-positive rate wajar: modul adblocker legit (banyak edit hosts) tidak ke-flag DANGER
- Verdict + daftar `Finding` (rule mana, baris mana, kenapa) bisa ditampilkan

**Catatan:** Setiap `Finding` harus **explainable** — sebutkan file, nomor baris, potongan kode pemicu (dipotong aman), dan penjelasan singkat bahasa Indonesia. Ini penting untuk UI warning.

---

### FASE 3 — App UI + Flow Install Gate · PRIORITAS UTAMA (jawaban Tomoe)
**Deliverable:**
- Layar utama: tombol **"Scan Modul"** → file picker (SAF/`ACTION_OPEN_DOCUMENT`) pilih `.zip`
- Layar hasil scan:
  - Verdict besar (hijau/kuning/merah) + skor
  - Daftar temuan (expandable, per `Finding`)
  - **Flow gate sesuai permintaan Tomoe:**
    - CLEAN → tombol **"Lanjutkan Install"** aktif
    - WARNING → dialog: *"Modul ini punya temuan berisiko. Tetap install?"* → [Batal] / [Saya paham, lanjut]
    - DANGER → install **diblok**, tombol lanjut disabled, ada teks "Ditolak demi keamanan" (+ override tersembunyi di Settings kalau mau)
- Aksi "Lanjutkan Install": panggil APatch untuk flash modul via root shell:
  `su -c "/data/adb/ap/bin/busybox sh <installer>"` atau lewat perintah APM yang sesuai (cek dokumentasi APatch versi terpasang saat implementasi)
- Layar Settings: threshold skor, toggle VT, input VT API key, toggle tiap rule

**Acceptance criteria:**
- Tomoe bisa pilih zip → lihat verdict → keputusan gate sesuai aturan di atas
- Modul DANGER benar-benar tidak bisa lanjut tanpa override
- Root request muncul & ditangani (APatch kasih akses su)
- UI Compose, ringan, tidak ada operasi berat di main thread (scan di coroutine `Dispatchers.Default`)

**Catatan penting soal "install lewat app":** Cara paling aman & kompatibel = app **tidak reimplement installer**, tapi memanggil mekanisme install APatch yang sudah ada terhadap file zip yang sudah diverifikasi. Verifikasi ModGuard = **gate di depan**, bukan mengganti installer APatch. Saat implementasi, cek apakah APatch versi Tomoe expose perintah CLI install modul; kalau tidak, fallback: app hanya beri verdict + "buka di APatch Manager".

---

### FASE 4 — VirusTotal Integration · PRIORITAS #3 Tomoe
**Deliverable (di `:core`, package `.vt`):**
- Client VT API v3, **hash-first strategy**: kirim SHA-256 dulu (`GET /files/{hash}`) — kalau sudah pernah discan, hasil langsung tanpa upload → **hemat kuota & privasi**
- Kalau hash belum dikenal DAN user setuju → upload file (`POST /files`, limit 32MB untuk upload langsung)
- Parse hasil: jumlah engine yang flag → feed ke rule `KNOWN_GOOD` / tambah skor kalau banyak deteksi
- Rate limit guard: Public API = **500 req/hari, 4 req/menit**. Implement throttle + cache lokal hasil per-hash.
- API key disimpan aman (EncryptedSharedPreferences), **jangan hardcode**

**Acceptance criteria:**
- Scan modul yang hash-nya sudah ada di VT → hasil enrichment muncul tanpa upload
- Tanpa API key → fitur VT gracefully disabled, scan lokal tetap jalan
- Throttle bekerja (tidak lewat 4/menit)

**Catatan legal:** VT Public API **gratis** tapi **dilarang untuk produk/layanan komersial**. Selama ModGuard dipakai personal Tomoe / gratis untuk komunitas, ini oke. Kalau nanti dikomersialkan, wajib upgrade ke Premium (mahal, custom quote). Simpan catatan ini.

---

### FASE 5 — Baseline & Diff Monitoring (sesudah install) · PRIORITAS #4 Tomoe
**Deliverable:**
- Fungsi root: baca `/data/adb/modules/` → snapshot tiap modul (list file + hash + isi `module.prop`) → simpan sebagai baseline (Room DB lokal)
- **Event-driven monitoring, BUKAN polling** (demi baterai):
  - Opsi A (ringan, direkomendasikan): scan on-demand + saat app dibuka + `boot-completed` sekali
  - Opsi B (lebih real-time): `FileObserver`/inotify pada `/data/adb/modules/` — hanya jika perlu, dan hati-hati konsumsi resource
- Diff engine: bandingkan snapshot sekarang vs baseline → laporkan file yang berubah/ditambah tanpa update versi resmi (red flag), modul baru yang muncul, script yang dimodifikasi pasca-install
- Notifikasi Android kalau ada perubahan mencurigakan

**Acceptance criteria:**
- Ubah manual satu file di modul terpasang → diff mendeteksi & lapor
- Konsumsi baterai minimal (verifikasi tidak ada wakelock/loop terus-menerus)
- Baseline bisa di-reset/re-baseline dari UI

**Catatan performa (jawaban Tomoe soal "tidak memberatkan"):** Prioritaskan **Opsi A**. inotify pada folder kecil sebenarnya murah, tapi hindari daemon foreground permanen. Gunakan `WorkManager` untuk scan periodik jarang (misal sekali saat boot + manual), bukan service yang hidup terus.

---

### FASE 6 — Wrapper CLI (Termux) & OrangeFox
**Deliverable:**
- Script `modguard-scan` untuk Termux: panggil engine `:core` (via JAR + `app_process`, atau port rule ke shell/python) → verdict di terminal, exit code sesuai (0=clean, 1=warning, 2=danger)
- Script cadangan untuk OrangeFox recovery: versi shell murni yang bisa scan zip sebelum boot (untuk kondisi darurat / device tidak bisa boot normal). Karena recovery terbatas, ini versi minimal (parsing prop + grep pola bahaya utama).

**Acceptance criteria:**
- `modguard-scan modul.zip` di Termux keluarkan verdict + exit code benar
- Script recovery jalan di lingkungan BusyBox OrangeFox tanpa dependency berat

---

### FASE 7 — Distribusi sebagai APatch Module (opsional, background guard)
**Deliverable:**
- Package ModGuard sebagai APatch module dengan `boot-completed.sh` yang menjalankan baseline check sekali saat boot
- Manfaatkan **WebUI APatch** (`webroot/`) untuk UI ringan berbasis web di dalam APatch Manager (pakai JS bridge `exec`, `toast`, `listPackages`)
- `module.prop` benar, deteksi env `APATCH=true`, pakai BusyBox `/data/adb/ap/bin/busybox`

**Acceptance criteria:**
- Modul ter-flash di APatch, `boot-completed.sh` jalan sekali & tidak memperlambat boot
- WebUI bisa dibuka dari APatch Manager

---

## 6. Tech Stack Ringkas

| Layer | Pilihan | Alasan |
|-------|---------|--------|
| Bahasa | Kotlin | Native Android, share ke `:core` JVM |
| UI | Jetpack Compose | Modern, ringan, deklaratif |
| Core logic | Kotlin murni (`:core`) | Reusable ke CLI & module |
| DB lokal | Room | Baseline & cache VT |
| Async | Coroutines | Scan off main-thread |
| Zip | `java.util.zip` | Bawaan, tak perlu lib eksternal |
| HTTP (VT) | Ktor client / OkHttp | Ringan |
| Secrets | EncryptedSharedPreferences | Simpan VT key |
| Background | WorkManager + FileObserver | Event-driven, hemat baterai |
| Build | Gradle (version catalog) | Standar |

---

## 7. Yang TIDAK Dikerjakan di MVP (scope guard)

- ML/AI-based detection (rule-based dulu)
- Analisis dinamis / sandbox eksekusi modul
- KPM (kernel patch module) & Lua module scanning mendalam
- Multi-user / cloud sync / akun
- Publikasi ke Play Store (butuh pertimbangan karena butuh root)

---

## 8. Risiko & Catatan

- **Root = tanggung jawab besar.** App minta akses su; pastikan tidak menyalahgunakan & jelas ke user apa yang diakses.
- **False positive** akan terjadi — makanya WARNING minta konfirmasi user, bukan blok total.
- **False negative** juga mungkin — malware canggih bisa lolos rule sederhana. Jangan janjikan "100% aman" ke user; framing = "lapisan pertahanan tambahan".
- **Kompatibilitas APatch** berubah antar versi — cek dokumentasi versi terpasang saat implementasi Fase 3 & 7.
- **VT Public API** tidak untuk komersial — patuhi kalau nanti dirilis publik.

---

## 9. Urutan Eksekusi Ringkas (untuk Claude Code)

```
Fase 0  → scaffolding (app + :core)                    [test build]
Fase 1  → zip parser di :core                          [unit test]
Fase 2  → rule engine + scoring                        [unit test]  ← inti deteksi
Fase 3  → UI + install gate (CLEAN/WARNING/DANGER)     [test di device] ← prioritas Tomoe
Fase 4  → VirusTotal (hash-first)                      [test]
Fase 5  → baseline + diff (event-driven, hemat batt)   [test batt]
Fase 6  → CLI Termux + OrangeFox wrapper               [test]
Fase 7  → APatch module + WebUI (opsional)             [test boot]
```

**Aturan main:** kerjakan satu fase, buktikan acceptance criteria, minta Tomoe konfirmasi, baru lanjut. Jangan generate seluruh app sekaligus.
