#!/usr/bin/env bash
set -euo pipefail

# Pulls DevLens notes and reports from an Android debug/dev app over ADB.
# Usage: ./devlens-pull.sh <package_name> [output_dir] [adb_serial]

PACKAGE="${1:?Usage: $0 <package_name> [output_dir] [adb_serial]}"
OUT_DIR="${2:-./devlens-reports}"
SERIAL="${3:-}"

ADB_ARGS=()
if [[ -n "$SERIAL" ]]; then
  ADB_ARGS=(-s "$SERIAL")
fi

mkdir -p "$OUT_DIR"

if adb "${ADB_ARGS[@]}" shell run-as "$PACKAGE" test -f files/devlens/notes.json; then
  adb "${ADB_ARGS[@]}" shell run-as "$PACKAGE" cat files/devlens/notes.json > "$OUT_DIR/notes.json"
  echo "Saved notes to $OUT_DIR/notes.json"
else
  echo "No notes.json found for $PACKAGE"
fi

if adb "${ADB_ARGS[@]}" shell run-as "$PACKAGE" test -d files/devlens/reports; then
  mkdir -p "$OUT_DIR/reports"
  for file in $(adb "${ADB_ARGS[@]}" shell run-as "$PACKAGE" ls files/devlens/reports | tr -d '\r'); do
    [[ "$file" =~ \.(md|json)$ ]] || continue
    adb "${ADB_ARGS[@]}" shell run-as "$PACKAGE" cat "files/devlens/reports/$file" > "$OUT_DIR/reports/$file"
  done
  echo "Synced reports to $OUT_DIR/reports"
fi
