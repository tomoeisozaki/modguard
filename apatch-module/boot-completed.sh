#!/system/bin/sh
# Safety net: pastikan watcher hidup (bila service.sh gagal). TIDAK men-scan
# modul terinstall — event-driven saja. Berjalan dari salinan engine stabil.
MG=/data/adb/modguard
(
  [ -f "$MG/watch.pid" ] || [ ! -f "$MG/scan.sh" ] || sh "$MG/scan.sh" start-watch >/dev/null 2>&1
) &
