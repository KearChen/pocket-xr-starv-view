#!/system/bin/sh
# MIUI DisplayModeDirectorImpl reads this at system_server start:
#   mBspSupportExtraDisplayHigRefreshRate = getprop(...) == 1
# With it set, the external display vote becomes (0, miui_refresh_rate) instead of (0, 60).
/data/adb/ksu/bin/resetprop -n vendor.display.support_builtin_high_fps_when_pluggable_connected 1