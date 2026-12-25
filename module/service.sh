#!/system/bin/sh
# BingWall 必应每日壁纸 - Magisk late_start service.
# Must not block: everything long-running is detached (nsenter + setsid).
MODDIR=${0%/*}
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh"
bingwall_runtime_init
bingwall_log "service.sh: spawn boot worker"
bingwall_spawn_detached "$MODDIR" "$MODDIR/scripts/boot.sh" boot
exit 0
