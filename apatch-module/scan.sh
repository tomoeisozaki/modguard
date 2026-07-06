#!/system/bin/sh
# ModGuard — engine pemindai modul root (pure shell, sisi root).
#
# Menilai bahaya modul dengan: (1) heuristik statis offline, (2) database hash
# jahat offline (bisa ditambah dari sumber lain), (3) VirusTotal (hasil di-cache
# offline). Cache per-fingerprint: modul yang tak berubah TIDAK discan ulang;
# begitu modul di-update (fingerprint berubah) otomatis discan ulang.
#
# Perintah:
#   baseline | check | scan-installed | scan-module <id> | scan-zip <zip>
#   db-add <file> | db-stats | vt-lookup <sha256>
#   start-watch | stop-watch | on-event <mask> <dir> <file>
#
# Override path untuk pengujian: MG_MODULES_DIR, MG_DATA
# Nonaktifkan jaringan VT saat uji: MG_VT_DISABLE=1

MG_MODULES_DIR="${MG_MODULES_DIR:-/data/adb/modules}"
# Direktori staging tempat install/update modul mendarat SEBELUM reboot — dipantau
# agar modul baru/ter-update discan langsung tanpa perlu reboot.
MG_UPDATE_DIR="${MG_UPDATE_DIR:-/data/adb/modules_update}"
MG_DATA="${MG_DATA:-/data/adb/modguard}"
PENDING="$MG_DATA/pending"
DEBOUNCE="${MG_DEBOUNCE:-5}"   # detik tenang sebelum menganggap install/update selesai
DB_DIR="$MG_DATA/db"
BAD_HASHES="$DB_DIR/bad_hashes.txt"
VT_CACHE="$MG_DATA/cache/vt"      # per-hash: isi "malicious total"
MOD_CACHE="$MG_DATA/cache/mod"    # per-fingerprint: isi "verdict score"
VT_KEY_FILE="$MG_DATA/vt_api_key"
IGNORE_FILE="$MG_DATA/ignore.txt"
ALERT_LOG="$MG_DATA/alerts.log"
PID_FILE="$MG_DATA/watch.pid"

WARN_AT=30
DANGER_AT=70
VT_MAX_CALLS=8          # batas lookup jaringan per scan modul (hemat kuota)
VT_SLEEP=15             # jeda antar lookup (≈4/menit)
APP_PKG="dev.tomoeisozaki.modguard"

mkdir -p "$DB_DIR" "$VT_CACHE" "$MOD_CACHE" 2>/dev/null

# --- BusyBox / tools ---
mg_busybox() {
  if [ -x /data/adb/ap/bin/busybox ]; then echo /data/adb/ap/bin/busybox
  elif [ -x /data/adb/ksu/bin/busybox ]; then echo /data/adb/ksu/bin/busybox
  elif [ -x /data/adb/magisk/busybox ]; then echo /data/adb/magisk/busybox
  elif command -v busybox >/dev/null 2>&1; then command -v busybox
  else echo ""; fi
}
BB="$(mg_busybox)"
_bb() { if [ -n "$BB" ]; then "$BB" "$@"; else "$@"; fi; }

mg_sha256_file() { _bb sha256sum "$1" 2>/dev/null | awk '{print $1}'; }
mg_sha256_stdin() { _bb sha256sum 2>/dev/null | awk '{print $1}'; }

mg_net() { # url -> stdout body ; pakai curl/wget dgn header x-apikey
  key="$1"; url="$2"
  if command -v curl >/dev/null 2>&1; then
    curl -s -m 25 -H "x-apikey: $key" "$url"
  elif [ -n "$BB" ]; then
    "$BB" wget -q -T 25 --header="x-apikey: $key" -O - "$url" 2>/dev/null
  else
    wget -q -O - --header="x-apikey: $key" "$url" 2>/dev/null
  fi
}

# File volatile/bookkeeping (manager root & magic mount) yang dikecualikan dari
# fingerprint. HARUS sama dengan isVolatilePath() di app agar fingerprint cocok.
mg_is_volatile() { # relpath
  case "$1" in
    disable|remove|skip_mount|update|verified) return 0 ;;
    .core|.core/*|*/.core/*) return 0 ;;
    .rmlist|*/.rmlist) return 0 ;;
    .wh.*|*/.wh.*) return 0 ;;
    *.log) return 0 ;;
  esac
  return 1
}

# --- Fingerprint & heuristik statis ---
# Fingerprint kanonik = SHA-256 dari baris "relpath:filehash\n" (urut path),
# tanpa file volatile. HARUS identik dengan app (InstalledModulesRepository).
mg_fingerprint() { # dir
  ( cd "$1" 2>/dev/null || exit 0
    find . -type f 2>/dev/null | LC_ALL=C sort | while IFS= read -r f; do
      rel="${f#./}"
      mg_is_volatile "$rel" && continue
      printf '%s:%s\n' "$rel" "$(mg_sha256_file "$f")"
    done
  ) | mg_sha256_stdin
}

mg_static_score() { # dir -> echo score
  s=0
  scripts=$(find "$1" -type f -name '*.sh' 2>/dev/null)
  hit() { [ -n "$scripts" ] && printf '%s\n' "$scripts" | xargs grep -Eiq "$1" 2>/dev/null; }
  hit 'wget|curl|busybox[[:space:]]+wget'                 && s=$((s+40))
  hit 'base64[[:space:]]+-{1,2}d|--decode|eval'           && s=$((s+50))
  hit 'pm[[:space:]]+install|\.apk'                       && s=$((s+45))
  hit 'stratum\+tcp|xmrig|minerd'                         && s=$((s+70))
  hit 'nc[[:space:]]+-e|/dev/tcp/|bash[[:space:]]+-i'     && s=$((s+70))
  hit 'chmod[[:space:]]+777|remount,rw|dd[[:space:]]+if=' && s=$((s+20))
  hit '/data/data/|keystore'                              && s=$((s+30))
  hit 'crontab|/etc/init\.d|init\.d/'                     && s=$((s+25))
  if find "$1" -type f 2>/dev/null | grep -Eq '/system/(bin|xbin|lib)[^/]*/'; then s=$((s+25)); fi
  prop="$1/module.prop"
  if [ ! -f "$prop" ]; then s=$((s+10)); elif ! grep -Eiq '^author=[^[:space:]]' "$prop" 2>/dev/null; then s=$((s+10)); fi
  echo "$s"
}

mg_verdict() { if [ "$1" -ge "$DANGER_AT" ]; then echo DANGER; elif [ "$1" -ge "$WARN_AT" ]; then echo WARNING; else echo CLEAN; fi; }

# --- VirusTotal lookup dgn cache offline ---
vt_key() { [ -f "$VT_KEY_FILE" ] && head -n1 "$VT_KEY_FILE" | tr -d ' \t\r\n'; }

# echo "malicious total" (dari cache jika ada; jaringan jika perlu & mungkin); "" jika tak diketahui
vt_lookup() { # hash
  h="$1"
  cf="$VT_CACHE/$h"
  if [ -f "$cf" ]; then cat "$cf"; return 0; fi          # OFFLINE: pakai cache
  [ "${MG_VT_DISABLE:-0}" = "1" ] && return 1
  key="$(vt_key)"; [ -z "$key" ] && return 1              # tanpa key: lewati
  resp="$(mg_net "$key" "https://www.virustotal.com/api/v3/files/$h")"
  [ -z "$resp" ] && return 1
  # 404 = belum dikenal VT → cache sebagai "0 0" agar tak dilookup ulang
  if printf '%s' "$resp" | grep -q '"NotFoundError"'; then echo "0 0" > "$cf"; cat "$cf"; return 0; fi
  stats="$(printf '%s' "$resp" | grep -oE '"last_analysis_stats"[[:space:]]*:[[:space:]]*\{[^}]*\}')"
  [ -z "$stats" ] && return 1
  mal=$(printf '%s' "$stats" | grep -oE '"malicious"[[:space:]]*:[[:space:]]*[0-9]+' | grep -oE '[0-9]+$' | head -1)
  sus=$(printf '%s' "$stats" | grep -oE '"suspicious"[[:space:]]*:[[:space:]]*[0-9]+' | grep -oE '[0-9]+$' | head -1)
  und=$(printf '%s' "$stats" | grep -oE '"undetected"[[:space:]]*:[[:space:]]*[0-9]+' | grep -oE '[0-9]+$' | head -1)
  har=$(printf '%s' "$stats" | grep -oE '"harmless"[[:space:]]*:[[:space:]]*[0-9]+' | grep -oE '[0-9]+$' | head -1)
  flagged=$(( ${mal:-0} + ${sus:-0} ))
  total=$(( ${mal:-0} + ${sus:-0} + ${und:-0} + ${har:-0} ))
  echo "$flagged $total" > "$cf"
  cat "$cf"
}

# Skor kontribusi VT untuk sebuah modul (cek hash tiap file, cache-first).
# Sleep rate-limit HANYA saat benar-benar memanggil jaringan.
vt_score_module() { # dir -> echo score
  s=0; calls=0
  key="$(vt_key)"; online=1
  { [ "${MG_VT_DISABLE:-0}" = "1" ] || [ -z "$key" ]; } && online=0
  for f in $(find "$1" -type f 2>/dev/null); do
    h="$(mg_sha256_file "$f")"; [ -z "$h" ] && continue
    if grep -qiF "$h" "$BAD_HASHES" 2>/dev/null; then s=$((s+80)); continue; fi
    cf="$VT_CACHE/$h"
    if [ -f "$cf" ]; then
      res="$(cat "$cf")"
    elif [ "$online" = "1" ] && [ "$calls" -lt "$VT_MAX_CALLS" ]; then
      calls=$((calls+1)); [ "$calls" -gt 1 ] && sleep "$VT_SLEEP"
      res="$(vt_lookup "$h")" || continue
    else
      continue
    fi
    fl=$(echo "$res" | awk '{print $1}')
    [ "${fl:-0}" -gt 0 ] && s=$((s + 30 + fl*10))
  done
  [ "$s" -gt 100 ] && s=100
  echo "$s"
}

# Apakah modul (id:version) sudah diabaikan user? Berbasis versi agar stabil
# terhadap keributan file (mis. magic mount) — hanya batal saat versi berubah.
is_ignored() { # id version
  [ -f "$IGNORE_FILE" ] && grep -qxF "$1:$2" "$IGNORE_FILE"
}

# --- Scan sebuah modul dgn cache per-fingerprint ---
# Alert HANYA dikirim saat scan baru (bukan cache → tidak berulang untuk modul
# yang tak berubah) dan modul belum diabaikan.
scan_module_dir() { # dir -> echo "verdict score (cache|fresh)"
  dir="${1%/}"
  id="$(basename "$dir")"
  fp="$(mg_fingerprint "$dir")"
  cache="$MOD_CACHE/$fp"
  if [ -n "$fp" ] && [ -f "$cache" ]; then
    echo "$(cat "$cache") cache"; return 0
  fi
  st="$(mg_static_score "$dir")"
  vt="$(vt_score_module "$dir")"
  total=$(( st + vt )); [ "$total" -gt 100 ] && total=100
  v="$(mg_verdict "$total")"
  [ -n "$fp" ] && echo "$v $total" > "$cache"
  ver="$(grep -E '^version=' "$dir/module.prop" 2>/dev/null | head -n1 | cut -d= -f2-)"
  if [ "$v" = "DANGER" ] && ! is_ignored "$id" "$ver"; then
    mg_alert "$id" "$v" "$total" "$ver"
  fi
  echo "$v $total fresh"
}

# --- Perintah publik ---
cmd_scan_module() {
  d="$MG_MODULES_DIR/$1"
  [ -d "$d" ] || { echo "Error: modul '$1' tidak ada"; return 3; }
  out="$(scan_module_dir "$d")"
  v=$(echo "$out" | awk '{print $1}'); sc=$(echo "$out" | awk '{print $2}'); src=$(echo "$out" | awk '{print $3}')
  echo "$1: $v ($sc) [$src]"
  case "$v" in DANGER) return 2;; WARNING) return 1;; *) return 0;; esac
}

cmd_scan_installed() {
  echo "["; first=1
  [ -d "$MG_MODULES_DIR" ] || { echo "]"; return 0; }
  for d in "$MG_MODULES_DIR"/*/; do
    [ -d "$d" ] || continue
    id=$(basename "${d%/}")
    name=$(grep -E '^name=' "$d/module.prop" 2>/dev/null | head -n1 | cut -d= -f2-); [ -z "$name" ] && name="$id"
    out="$(scan_module_dir "${d%/}")"
    v=$(echo "$out" | awk '{print $1}'); sc=$(echo "$out" | awk '{print $2}')
    [ "$first" -eq 1 ] && first=0 || echo ","
    printf '  {"id":"%s","name":"%s","score":%s,"verdict":"%s"}' "$id" "$name" "$sc" "$v"
  done
  echo ""; echo "]"
}

cmd_scan_zip() {
  z="$1"; [ -f "$z" ] || { echo "Error: zip tidak ditemukan"; return 3; }
  tmp="$MG_DATA/.tmpzip.$$"; rm -rf "$tmp"; mkdir -p "$tmp"
  _bb unzip -o -q "$z" -d "$tmp" 2>/dev/null || { echo "Error: zip rusak"; rm -rf "$tmp"; return 3; }
  out="$(scan_module_dir "$tmp")"; rm -rf "$tmp"
  v=$(echo "$out" | awk '{print $1}'); sc=$(echo "$out" | awk '{print $2}')
  echo "$v $sc"
  case "$v" in DANGER) return 2;; WARNING) return 1;; *) return 0;; esac
}

# --- Baseline & diff ---
cmd_snapshot() {
  [ -d "$MG_MODULES_DIR" ] || return 0
  for d in "$MG_MODULES_DIR"/*/; do [ -d "$d" ] || continue; echo "$(basename "${d%/}"):$(mg_fingerprint "${d%/}")"; done
}
cmd_baseline() { cmd_snapshot > "$MG_DATA/baseline.txt"; echo "Baseline: $(grep -c . "$MG_DATA/baseline.txt" 2>/dev/null) modul"; }
cmd_check() {
  base="$MG_DATA/baseline.txt"; report="$MG_DATA/report.txt"
  [ -f "$base" ] || { cmd_baseline >/dev/null; echo "Baseline pertama dibuat." | tee "$report"; return 0; }
  : > "$report"
  cmd_snapshot | while IFS=: read -r id fp; do
    old=$(grep "^$id:" "$base" | head -n1 | cut -d: -f2)
    if [ -z "$old" ]; then echo "BARU: $id" >> "$report"
    elif [ "$old" != "$fp" ]; then echo "BERUBAH: $id" >> "$report"; fi
  done
  n=$(grep -c . "$report" 2>/dev/null || echo 0)
  if [ "${n:-0}" -gt 0 ]; then echo "$n anomali:"; cat "$report"; else echo "Tidak ada anomali." | tee "$report"; fi
}

# --- Database offline ---
cmd_db_add() { # file (format apa saja; ambil semua token 64-hex)
  f="$1"; [ -f "$f" ] || { echo "Error: file tidak ada"; return 3; }
  before=$(grep -c . "$BAD_HASHES" 2>/dev/null || echo 0)
  grep -oiE '[a-f0-9]{64}' "$f" | tr 'A-F' 'a-f' >> "$BAD_HASHES"
  LC_ALL=C sort -u "$BAD_HASHES" -o "$BAD_HASHES"
  after=$(grep -c . "$BAD_HASHES" 2>/dev/null || echo 0)
  echo "DB: +$((after-before)) hash (total $after)"
}
cmd_db_stats() {
  echo "bad_hashes: $(grep -c . "$BAD_HASHES" 2>/dev/null || echo 0)"
  echo "vt_cache:   $(ls -1 "$VT_CACHE" 2>/dev/null | wc -l | tr -d ' ')"
  echo "mod_cache:  $(ls -1 "$MOD_CACHE" 2>/dev/null | wc -l | tr -d ' ')"
}

# --- Alert (log + broadcast ke app bila ada) ---
mg_alert() { # id verdict score version
  echo "$(date '+%Y-%m-%d %H:%M:%S') $2 $1 (skor $3)" >> "$ALERT_LOG"
  log -t ModGuard "$2 modul $1 (skor $3)" 2>/dev/null
  am broadcast -a "$APP_PKG.action.ALERT" -n "$APP_PKG/.monitor.AlertReceiver" \
    --es id "$1" --es verdict "$2" --es score "$3" --es version "${4:-}" >/dev/null 2>&1
}

# --- Watcher realtime (inotifyd; tidur di kernel, hemat baterai) ---
# Event-driven MURNI: hanya men-scan modul yang BARU dipasang atau DIPERBARUI —
# tidak ada sweep semua modul terinstall, dan update terdeteksi tanpa reboot
# karena direktori staging (modules_update) ikut dipantau.
INOTIFYD="$(command -v inotifyd 2>/dev/null)"; [ -z "$INOTIFYD" ] && [ -n "$BB" ] && INOTIFYD="$BB inotifyd"

# Folder modul teratas dari sebuah path event (di modules atau modules_update).
mg_module_dir_of() { # path -> echo "<root>/<id>" atau kosong
  for root in "$MG_MODULES_DIR" "$MG_UPDATE_DIR"; do
    case "$1" in
      "$root"/*) rest="${1#"$root"/}"; echo "$root/${rest%%/*}"; return 0 ;;
    esac
  done
  return 1
}

cmd_start_watch() {
  cmd_stop_watch
  [ -z "$INOTIFYD" ] && { echo "inotifyd tidak tersedia"; return 3; }
  self="$MG_DATA/scan.sh"; [ -f "$self" ] || self="$0"
  # Pantau folder modul + staging update + tiap subdirektori (rekursif).
  set --
  for root in "$MG_MODULES_DIR" "$MG_UPDATE_DIR"; do
    [ -d "$root" ] || continue
    set -- "$@" "$root:cn"
    for sub in $(find "$root" -type d 2>/dev/null); do set -- "$@" "$sub:cwmedD"; done
  done
  [ "$#" -eq 0 ] && { echo "tidak ada folder modul untuk dipantau"; return 0; }
  ( $INOTIFYD "$self" "$@" ) &
  echo $! > "$PID_FILE"
  echo "watch aktif (pid $(cat "$PID_FILE"))"
}
cmd_stop_watch() {
  [ -f "$PID_FILE" ] && kill "$(cat "$PID_FILE")" 2>/dev/null
  rm -f "$PID_FILE"
}

# Status service/module dalam format key=value (dibaca app).
cmd_status() {
  pid="$(cat "$PID_FILE" 2>/dev/null)"
  running=0
  if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null; then running=1
  elif command -v pgrep >/dev/null 2>&1 && pgrep -f inotifyd >/dev/null 2>&1; then running=1
  elif ps 2>/dev/null | grep -q '[i]notifyd'; then running=1
  fi
  echo "installed=$([ -d "$MG_MODULES_DIR/modguard" ] && echo 1 || echo 0)"
  echo "engine=$([ -f "$MG_DATA/scan.sh" ] && echo 1 || echo 0)"
  echo "watcher=$running"
  echo "pid=${pid:-}"
  echo "version=$(grep '^version=' "$MG_MODULES_DIR/modguard/module.prop" 2>/dev/null | cut -d= -f2-)"
  echo "badhashes=$(grep -c . "$BAD_HASHES" 2>/dev/null || echo 0)"
  echo "vtcache=$(ls -1 "$VT_CACHE" 2>/dev/null | wc -l | tr -d ' ')"
  echo "apikey=$([ -s "$VT_KEY_FILE" ] && echo 1 || echo 0)"
  echo "lastalert=$(tail -n1 "$ALERT_LOG" 2>/dev/null)"
}

# Dipanggil inotifyd: $1=mask $2=dir $3=file
# Debounce: install/update menulis banyak file → kita tunggu "tenang" DEBOUNCE
# detik, lalu scan modul terdampak SEKALI (cache mencegah scan berulang).
cmd_on_event() {
  dir="$2"
  # Modul baru muncul / hilang di root → segarkan daftar watch agar subdir baru ikut.
  case "$dir" in "$MG_MODULES_DIR"|"$MG_UPDATE_DIR") cmd_start_watch >/dev/null 2>&1 ;; esac

  moddir="$(mg_module_dir_of "$dir")" || return 0
  id="$(basename "$moddir")"
  # Jangan scan modul ModGuard sendiri (update ModGuard tak memicu scan apa pun).
  [ "$id" = "modguard" ] && return 0
  mkdir -p "$PENDING"
  date +%s > "$PENDING/$id"
  (
    sleep "$DEBOUNCE"
    now=$(date +%s); last=$(cat "$PENDING/$id" 2>/dev/null)
    [ -z "$last" ] && exit 0
    # Ada event lebih baru? biarkan checker berikutnya yang menangani.
    [ $((now - last)) -lt "$DEBOUNCE" ] && exit 0
    rm -f "$PENDING/$id"
    # Hanya scan bila modul benar-benar sudah lengkap (punya module.prop).
    [ -f "$moddir/module.prop" ] || exit 0
    scan_module_dir "$moddir" >/dev/null 2>&1
  ) &
}

case "$1" in
  snapshot) cmd_snapshot ;;
  module-fp) mg_fingerprint "$MG_MODULES_DIR/$2" ;;
  scan-module) cmd_scan_module "$2" ;;
  scan-installed) cmd_scan_installed ;;
  scan-zip) cmd_scan_zip "$2" ;;
  baseline) cmd_baseline ;;
  check) cmd_check ;;
  db-add) cmd_db_add "$2" ;;
  db-stats) cmd_db_stats ;;
  vt-lookup) vt_lookup "$2" ;;
  start-watch) cmd_start_watch ;;
  stop-watch) cmd_stop_watch ;;
  status) cmd_status ;;
  on-event) shift; cmd_on_event "$@" ;;
  "") : ;;
  *) echo "Perintah tak dikenal: $1"; exit 3 ;;
esac
