#!/usr/bin/env bash
set -euo pipefail

SOURCE_DIR="${SOURCE_DIR:-artifacts/whatsapp}"
DEST_DIR="${DEST_DIR:-app/src/main/assets/payload}"
REQUIRE_WHATSAPP_APKS="${REQUIRE_WHATSAPP_APKS:-false}"

mkdir -p "$DEST_DIR"
rm -f "$DEST_DIR/WhatsApp.apk" "$DEST_DIR/old-WhatsApp.apk"

found=0
if [[ -f "$SOURCE_DIR/WhatsApp.apk" ]]; then
  cp "$SOURCE_DIR/WhatsApp.apk" "$DEST_DIR/WhatsApp.apk"
  found=$((found + 1))
fi
if [[ -f "$SOURCE_DIR/old-WhatsApp.apk" ]]; then
  cp "$SOURCE_DIR/old-WhatsApp.apk" "$DEST_DIR/old-WhatsApp.apk"
  found=$((found + 1))
fi

if [[ "$REQUIRE_WHATSAPP_APKS" == "true" && "$found" -ne 2 ]]; then
  echo "Required WhatsApp APKs are missing. Put both files in $SOURCE_DIR before building." >&2
  echo "Expected: $SOURCE_DIR/WhatsApp.apk and $SOURCE_DIR/old-WhatsApp.apk" >&2
  exit 2
fi

echo "Prepared $found WhatsApp APK asset(s)."
if [[ "$found" -lt 2 ]]; then
  echo "The app can still build, but the corresponding install buttons will report missing assets."
fi
