#!/system/bin/sh
# BingWall - Magisk app "Action" button.
# Shows the current state and forces an immediate refresh.
MODDIR=${0%/*}
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh"
bingwall_runtime_init

echo "========================================"
bingwall_print_status
echo "========================================"
echo ""
echo "正在触发立即更新（一般几秒，网络差时最多约 4 分钟）… | Triggering an immediate update (usually a few seconds; up to about 4 minutes on a slow network)…"
bingwall_trigger_update force
echo ""
bingwall_print_status
echo ""
echo "---- 最近 15 行模块日志 ---- | ---- Last 15 module log lines ----"
tail -n 15 "$BING_LOG" 2>/dev/null
