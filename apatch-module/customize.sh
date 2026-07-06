#!/system/bin/sh
# Dijalankan saat ModGuard dipasang ATAU diperbarui.
# Tujuan: ModGuard aktif SEGERA tanpa reboot, dan TIDAK menyapu/scan modul yang
# sudah terinstall saat pemasangan/pembaruan ModGuard.

ui_print "- Memasang/memperbarui ModGuard Guard"
ui_print "- Environment: ${APATCH:+APatch}${KSU:+KernelSU}${MAGISK_VER:+Magisk}"

MG=/data/adb/modguard
mkdir -p "$MG/db" "$MG/cache/vt" "$MG/cache/mod" "$MG/pending"

# Seed database hash jahat (contoh: hash EICAR). Tambah sumber lain via `db-add`.
[ -f "$MG/db/bad_hashes.txt" ] || \
  echo "275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f" > "$MG/db/bad_hashes.txt"
[ -f "$MG/vt_api_key" ] || : > "$MG/vt_api_key"

# Salinan engine yang STABIL & persisten — tidak tergantung path modul yang bisa
# berpindah antar update. Watcher berjalan dari sini, sehingga update ModGuard
# cukup memuat ulang salinan ini tanpa reboot.
cp -f "$MODPATH/scan.sh" "$MG/scan.sh"
chmod 0755 "$MG/scan.sh"

set_perm_recursive "$MODPATH" 0 0 0755 0755
chmod 0700 "$MG"; chmod 0600 "$MG/vt_api_key" 2>/dev/null

# Aktifkan watcher SEKARANG (restart bila update) — tanpa reboot, tanpa scan
# modul terinstall. `start-watch` menghentikan watcher lama lalu memulai yang baru.
ui_print "- Mengaktifkan watcher realtime (tanpa reboot)…"
if command -v setsid >/dev/null 2>&1; then
  setsid sh "$MG/scan.sh" start-watch </dev/null >/dev/null 2>&1 &
else
  nohup sh "$MG/scan.sh" start-watch >/dev/null 2>&1 &
fi

ui_print "- Selesai. ModGuard aktif sekarang; modul terinstall TIDAK discan ulang."
ui_print "- Modul yang kamu pasang/perbarui setelah ini discan otomatis (tanpa reboot)."
ui_print "- Atur API key VirusTotal di app ModGuard (Pengaturan)."
