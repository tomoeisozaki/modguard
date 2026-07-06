# Database antivirus offline ModGuard

Penilaian 3 lapis: **heuristik statis** (offline) → **database hash jahat** (offline,
bisa ditambah) → **VirusTotal** (hasil di-cache jadi offline). Verdict **DANGER**
diandalkan pada database hash + VirusTotal + isi payload yang benar-benar berbahaya —
**bukan** sekadar "ada base64" (itu sinyal lemah, sering false-positive).

## Format yang didukung

`db-add` (module) dan tombol **Update database** (app) menerima:
- **Daftar SHA-256 per baris** (`.txt`/`.csv`/apa pun) — semua token 64-hex diambil, `#` = komentar.
- **JSON `AvDatabase`** (app & CLI): `{ "badHashes": ["<sha256>"], "signatures": [ { "id","title","pattern","weight","severity" } ] }`.

> Hanya **SHA-256** yang cocok. Feed MD5/SHA-1-saja **tidak** dipakai.

## Dua cara memuat

**A. Auto-update di app** (Settings → Database Antivirus → URL → Update).
Fetcher app melakukan `GET` biasa (tanpa header khusus). Cocok untuk sumber yang
kuncinya di URL atau file yang kamu host sendiri.

**B. Di device via root** (untuk feed yang perlu header / diunduh manual):
```sh
su -c 'wget -O /sdcard/feed.txt "<url>"'
su -c 'sh /data/adb/modules/modguard/scan.sh db-add /sdcard/feed.txt'
su -c 'sh /data/adb/modules/modguard/scan.sh db-stats'
```

## Sumber gratis yang direkomendasikan

| Sumber | Isi | Cara pakai | Cocok cara |
|--------|-----|-----------|-----------|
| **MalShare** — `malshare.com` (API key gratis) | Hash harian (incl. SHA-256) | `https://malshare.com/api.php?api_key=KEY&action=getlist` (JSON) | **A** (kunci di URL) |
| **File yang kamu host** (GitHub raw / Gist / server) | Kurasi SHA-256 pilihanmu | Raw URL berisi 1 hash/baris | **A** |
| **abuse.ch MalwareBazaar** — `bazaar.abuse.ch/export/` | Dump SHA-256 lengkap/harian | Perlu **Auth-Key** header (akun gratis) → unduh manual | **B** |
| **abuse.ch ThreatFox** — `threatfox.abuse.ch/export/csv/` | IOC hash | Perlu Auth-Key → unduh manual | **B** |
| **Koodous** — `koodous.com` (fokus **Android/APK**) | Hash APK jahat | API/JSON | **B** |
| **VirusShare** — `virusshare.com` | Arsip hash | Unduh set, ambil SHA-256 | **B** |

> **Catatan realistis:** sebagian besar feed publik berisi malware PE/Windows; kecocokan
> dengan berkas modul root jarang kecuali modul memang membawa berkas malware yang dikenal.
> Untuk cakupan terbaik, **VirusTotal** (yang mengenal hash Android juga) tetap sinyal
> paling berguna; database offline adalah pelengkap untuk kondisi tanpa internet.

> **Lisensi:** patuhi ketentuan tiap sumber (banyak gratis untuk non-komersial), terutama
> bila ModGuard dirilis publik.

## Contoh: host daftar sendiri (paling mudah untuk auto-update)

Buat file teks (mis. di GitHub Gist → tombol "Raw"):
```
# hash modul yang kamu tahu jahat
275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f
<sha256 lain>
```
Tempel URL raw-nya di app → **Update database** → tersimpan & dipakai offline.

## VirusTotal

Isi API key di app (Settings). Hasil per-hash disimpan di `cache/vt/<hash>` → dipakai
**offline** berikutnya. Rate limit Public API (4/menit) dijaga otomatis.
