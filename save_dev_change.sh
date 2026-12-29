#!/data/data/com.termux/files/usr/bin/bash
set -e
CHANGES_DIR="/storage/emulated/0/Download/dev changes"
FILES_LIST="$CHANGES_DIR/studio_files.txt"
STAMP=$(date +"%Y%m%d_%H%M%S")
OUT_DIR="$CHANGES_DIR/change_$STAMP"
mkdir -p "$OUT_DIR"

while IFS= read -r f; do
  [ -f "$f" ] || continue
  mkdir -p "$OUT_DIR/$(dirname "$f")"
  cp "$f" "$OUT_DIR/$f"
done < "$FILES_LIST"

PKG_DIR=$(dirname "$(head -n 1 "$FILES_LIST")")
if [ -f "$PKG_DIR/WorkspaceStyleKit.kt" ]; then
  mkdir -p "$OUT_DIR/$PKG_DIR"
  cp "$PKG_DIR/WorkspaceStyleKit.kt" "$OUT_DIR/$PKG_DIR/"
fi

LATEST_BEFORE=$(ls -td "$CHANGES_DIR"/before_* | head -n 1)
diff -ruN "$LATEST_BEFORE" "$OUT_DIR" > "$OUT_DIR/changes.patch" || true
echo "Saved snapshot to: $OUT_DIR"
