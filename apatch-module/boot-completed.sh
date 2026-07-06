#!/system/bin/sh
# Saat boot selesai: satu kali baseline diff + scan modul yang berubah selagi
# device mati (mis. di-flash lewat recovery). Lalu pastikan watcher hidup.
# Semua di background — tidak memperlambat boot.
MODDIR=${0%/*}

(
  sh "$MODDIR/scan.sh" check > /data/adb/modguard/boot_report.txt 2>&1
  # Scan semua modul (cache-first: yang tak berubah dilewati cepat).
  sh "$MODDIR/scan.sh" scan-installed > /data/adb/modguard/last_scan.json 2>&1
  # Pastikan watcher aktif (jaga-jaga service.sh gagal start).
  [ -f /data/adb/modguard/watch.pid ] || sh "$MODDIR/scan.sh" start-watch >/dev/null 2>&1
) &
