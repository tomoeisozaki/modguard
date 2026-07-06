#!/system/bin/sh
# Saat boot: pastikan salinan engine stabil terbaru, lalu mulai watcher realtime.
# TIDAK menyapu/scan modul terinstall — event-driven saja.
MODDIR=${0%/*}
MG=/data/adb/modguard

(
  # Tunggu /data siap.
  i=0
  while [ ! -d /data/adb/modules ] && [ $i -lt 40 ]; do sleep 1; i=$((i+1)); done
  mkdir -p "$MG"
  # Segarkan salinan stabil dari versi modul saat ini, lalu jalankan watcher darinya.
  [ -f "$MODDIR/scan.sh" ] && cp -f "$MODDIR/scan.sh" "$MG/scan.sh" && chmod 0755 "$MG/scan.sh"
  sh "$MG/scan.sh" start-watch >/dev/null 2>&1
) &
