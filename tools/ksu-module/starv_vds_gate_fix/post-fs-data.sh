#!/system/bin/sh
# HyperOS 4 SurfaceFlinger refresh-rate gate fix for multiple virtual displays.
# Patched libsurfaceflinger.so (see patch_libsurfaceflinger.py in this repo):
#   SurfaceFlinger::addOutputsToRefreshArgs: "cbz w8, include" (0x340003a8) -> "b include" (0x1400001d)
# so every virtual display is composed every frame instead of being skipped by the shared frame counter.
# Drop the patched lib at files/libsurfaceflinger.so inside this module directory.
MODDIR=${0%/*}
SRC=$MODDIR/files/libsurfaceflinger.so
DST=/system_ext/lib64/libsurfaceflinger.so
LOG=$MODDIR/mount.log
echo "== $(date) post-fs-data ==" >> "$LOG" 2>/dev/null
[ -f "$SRC" ] || { echo "missing patched lib" >> "$LOG"; exit 0; }
[ -e "$DST" ] || { echo "dst missing" >> "$LOG"; exit 0; }
chown 0:0 "$SRC" 2>>"$LOG"
chmod 644 "$SRC" 2>>"$LOG"
chcon u:object_r:system_lib_file:s0 "$SRC" >>"$LOG" 2>&1
A=$(sha256sum "$SRC" | cut -d' ' -f1)
B=$(sha256sum "$DST" | cut -d' ' -f1)
if [ "$A" = "$B" ]; then
  echo "already patched" >> "$LOG"
  exit 0
fi
if mount --bind "$SRC" "$DST" >>"$LOG" 2>&1; then
  echo "bind mount OK" >> "$LOG"
else
  echo "bind mount FAILED" >> "$LOG"
fi
