#!/bin/sh
# Membangun zip APatch module ModGuard dari folder apatch-module/.
# Output: dist/modguard-apatch.zip
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SRC="$ROOT/apatch-module"
OUT="$ROOT/dist"
mkdir -p "$OUT"
rm -f "$OUT/modguard-apatch.zip"
cd "$SRC"
zip -r -q "$OUT/modguard-apatch.zip" module.prop customize.sh service.sh boot-completed.sh scan.sh -x '.*'
echo "OK: $OUT/modguard-apatch.zip"
unzip -l "$OUT/modguard-apatch.zip"
