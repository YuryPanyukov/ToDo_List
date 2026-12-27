#!/usr/bin/env bash
# snap.sh — снять один скриншот с работающего эмулятора и сохранить в ../screenshots.
set -euo pipefail

SDK_DIR="${HOME}/AppData/Local/Android/Sdk"
ADB="${SDK_DIR}/platform-tools/adb.exe"
SCREENSHOT_OUT="../screenshots"
mkdir -p "$SCREENSHOT_OUT"

LABEL="${1:-unknown_screen}"
TMP="./tmp_${LABEL}.png"

echo "[snap] Делаю скриншот ${LABEL}..."
"$ADB" shell screencap -p > "$TMP"
cp "$TMP" "$SCREENSHOT_OUT/${LABEL}.png"
rm -f "$TMP"

echo "[snap] Сохранено: $SCREENSHOT_OUT/${LABEL}.png, размер: $(stat -c%s "$SCREENSHOT_OUT/${LABEL}.png" 2>/dev/null || stat -f%z "$SCREENSHOT_OUT/${LABEL}.png") байт."
