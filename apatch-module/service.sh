#!/system/bin/sh
# Mulai watcher realtime (inotifyd) sekali saat service start. inotifyd tidur di
# kernel menunggu event — bukan loop polling, hampir nol CPU saat idle.
MODDIR=${0%/*}

# Tunggu /data siap (maks ~40 detik), lalu start watcher di background.
(
  i=0
  while [ ! -d /data/adb/modules ] && [ $i -lt 40 ]; do sleep 1; i=$((i+1)); done
  sh "$MODDIR/scan.sh" start-watch >/dev/null 2>&1
) &
