#!/sbin/sh
# ModGuard — pemindai darurat untuk OrangeFox / recovery (pure shell + busybox).
# Versi minimal: subset deteksi utama, TANPA JVM. Untuk analisis penuh gunakan
# app ModGuard atau modguard-cli.jar di Termux.
#
# Penggunaan: sh modguard-recovery.sh <modul.zip>
# Exit code: 0=AMAN  1=PERHATIAN  2=BERBAHAYA  3=error

ZIP="$1"
WARN_AT=30
DANGER_AT=70

if [ -z "$ZIP" ] || [ ! -f "$ZIP" ]; then
  echo "Error: berkas zip tidak ditemukan. Pakai: sh modguard-recovery.sh <modul.zip>"
  exit 3
fi
if ! command -v unzip >/dev/null 2>&1; then
  echo "Error: 'unzip' tidak tersedia di lingkungan ini."
  exit 3
fi

TMP="/tmp/modguard.$$"
rm -rf "$TMP"
mkdir -p "$TMP" || { echo "Error: tidak bisa membuat folder sementara."; exit 3; }
unzip -o -q "$ZIP" -d "$TMP" 2>/dev/null || { echo "Error: zip rusak / tak bisa diekstrak."; rm -rf "$TMP"; exit 3; }

score=0
echo "ModGuard (recovery) — memindai: $ZIP"
echo "-------------------------------------------"

add() {
  score=$((score + $1))
  echo "  +$1  $2"
}

# Kumpulkan semua script shell modul.
SCRIPTS=$(find "$TMP" -type f -name '*.sh' 2>/dev/null)

scan() { # regex  bobot  pesan
  if [ -n "$SCRIPTS" ] && printf '%s\n' "$SCRIPTS" | xargs grep -Eiq "$1" 2>/dev/null; then
    add "$2" "$3"
  fi
}

# --- Aturan (subset dari engine penuh) ---
scan 'wget|curl|busybox[[:space:]]+wget'      40 "Unduh dari internet di script"
scan 'base64[[:space:]]+-{1,2}d|--decode|eval' 50 "Payload tersembunyi (base64/eval)"
scan 'pm[[:space:]]+install|\.apk'             45 "Memasang APK dari luar"
scan 'stratum\+tcp|xmrig|minerd'               70 "Indikasi crypto miner"
scan 'nc[[:space:]]+-e|/dev/tcp/|bash[[:space:]]+-i'  70 "Indikasi reverse shell"
scan 'chmod[[:space:]]+777|remount,rw|dd[[:space:]]+if=' 20 "Perintah shell berisiko"
scan '/data/data/|keystore'                    30 "Akses path sensitif"
scan 'crontab|/etc/init\.d|init\.d/'           25 "Persistence cron/init.d"

# module.prop tidak ada / author kosong
PROP=$(find "$TMP" -type f -name module.prop 2>/dev/null | head -n1)
if [ -z "$PROP" ]; then
  add 10 "module.prop tidak ditemukan"
elif ! grep -Eiq '^author=[^[:space:]]' "$PROP" 2>/dev/null; then
  add 10 "module.prop tanpa author"
fi

# Binary baru di partisi system
if find "$TMP" -type f 2>/dev/null | grep -Eq '/system/(bin|xbin|lib)[^/]*/'; then
  add 25 "Binary baru di partisi system"
fi

rm -rf "$TMP"

# Klamp 0..100
[ "$score" -gt 100 ] && score=100
[ "$score" -lt 0 ] && score=0

echo "-------------------------------------------"
if [ "$score" -ge "$DANGER_AT" ]; then
  echo "[ BERBAHAYA ]  skor risiko: $score/100"
  exit 2
elif [ "$score" -ge "$WARN_AT" ]; then
  echo "[ PERHATIAN ]  skor risiko: $score/100"
  exit 1
else
  echo "[ AMAN ]  skor risiko: $score/100"
  exit 0
fi
