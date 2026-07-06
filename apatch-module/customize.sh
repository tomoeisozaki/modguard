#!/system/bin/sh
# Dijalankan saat install oleh APatch/Magisk/KernelSU.

ui_print "- Memasang ModGuard Guard (realtime)"
ui_print "- Environment: ${APATCH:+APatch}${KSU:+KernelSU}${MAGISK_VER:+Magisk}"

MG=/data/adb/modguard
mkdir -p "$MG/db" "$MG/cache/vt" "$MG/cache/mod"

# Seed database hash jahat (contoh: hash EICAR). Tambah sumber lain via `db-add`.
if [ ! -f "$MG/db/bad_hashes.txt" ]; then
  echo "275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f" > "$MG/db/bad_hashes.txt"
fi

# Salin API key VirusTotal dari app bila ada (opsional). Kalau tidak, buat file
# kosong yang bisa diisi user: echo <API_KEY> > /data/adb/modguard/vt_api_key
[ -f "$MG/vt_api_key" ] || : > "$MG/vt_api_key"

set_perm_recursive "$MODPATH" 0 0 0755 0755
set_perm "$MODPATH/scan.sh" 0 0 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/boot-completed.sh" 0 0 0755
chmod 700 "$MG"; chmod 600 "$MG/vt_api_key" 2>/dev/null

ui_print "- Menetapkan baseline awal & scan pertama…"
sh "$MODPATH/scan.sh" baseline
sh "$MODPATH/scan.sh" scan-installed > "$MG/last_scan.json" 2>&1

ui_print "- Selesai. Watcher realtime akan aktif setelah reboot."
ui_print "- Atur API key VirusTotal langsung di app ModGuard (Pengaturan)."
ui_print "  (app menuliskannya ke $MG/vt_api_key via root secara otomatis)"
