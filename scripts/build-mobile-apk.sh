#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

echo "==> Building Android Mobile App (BMAS-Mobile.apk)..."
./gradlew :app:assembleDebug --console=plain

APK_PATH="$ROOT_DIR/APK_DOWNLOAD/BMAS-Mobile.apk"
if [[ ! -f "$APK_PATH" ]]; then
  echo "ERROR: Expected APK not found at $APK_PATH" >&2
  exit 1
fi

SIZE_BYTES=$(wc -c < "$APK_PATH" | tr -d ' ')
echo "==> Built: $APK_PATH ($SIZE_BYTES bytes)"
if (( SIZE_BYTES >= 16777216 )); then
  echo "WARNING: APK exceeds 16 MiB ($SIZE_BYTES bytes); check Code File Explorer download limit."
fi
