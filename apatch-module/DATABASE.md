# Database antivirus offline ModGuard

Module menilai modul dengan 3 lapis: **heuristik statis** (offline) → **database
hash jahat** (offline, bisa ditambah) → **VirusTotal** (hasil di-cache jadi
offline). Cache per-fingerprint: modul tak berubah tidak discan ulang; begitu
di-update, otomatis discan ulang.

## Menambah database dari sumber lain

`db-add` menerima **file apa pun** (TXT/CSV/JSON) dan mengekstrak semua token
**SHA-256** (64 hex). Feed yang hanya MD5/SHA-1 tidak cocok (skema kita SHA-256).

```sh
# Contoh di device (via root):
su -c 'sh /data/adb/modules/modguard/scan.sh db-add /sdcard/feed.txt'
su -c 'sh /data/adb/modules/modguard/scan.sh db-stats'
```

## Rekomendasi sumber (gratis) & format

| Sumber | Isi | Format | Cocok? |
|--------|-----|--------|--------|
| **abuse.ch MalwareBazaar** — `bazaar.abuse.ch/export/` | Dump SHA-256 lengkap / harian | `.txt` (1 hash/baris) atau `.csv`; endpoint full berupa `.zip` (unzip dulu) | ✅ langsung |
| **abuse.ch ThreatFox** — `threatfox.abuse.ch/export/` | IOC termasuk file hash | CSV / JSON | ✅ (ambil SHA-256) |
| **MalShare** — `malshare.com` (perlu API key gratis) | Daftar hash harian | TXT/JSON (SHA-256 tersedia) | ✅ |
| **Koodous** — `koodous.com` (fokus Android) | Hash APK jahat | JSON/API | ✅ (SHA-256) |
| **VirusShare / MalwareBazaar by-tag** | Sampel bertag | TXT | ✅ jika SHA-256 |

> Lisensi tiap sumber beragam (banyak CC0/gratis non-komersial) — patuhi
> ketentuan masing-masing, terutama bila ModGuard dirilis publik.

## Format JSON internal (opsional)

Selain daftar hash mentah, app ModGuard memakai format `AvDatabase`:
```json
{ "badHashes": ["<sha256>"], "signatures": [
  { "id":"x", "title":"...", "pattern":"regex", "weight":60, "severity":"HIGH" } ],
  "updatedAt": 0 }
```
CLI (`modguard-cli.jar --db file.json`) dan app menerima format ini; module
(`scan.sh db-add`) cukup daftar hash.

## VirusTotal

Isi API key sekali (root): `echo <API_KEY> > /data/adb/modguard/vt_api_key`
Hasil per-hash disimpan di `cache/vt/<hash>` → **dipakai offline** berikutnya.
Rate limit Public API (4/menit) dijaga otomatis; lookup dibatasi per scan.
