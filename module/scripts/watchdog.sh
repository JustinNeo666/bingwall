#!/system/bin/sh
# BingWall Magisk module - watchdog: keeps the safety-net daemon alive.
MODDIR="${MODDIR:-/data/adb/modules/bingwall}"
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh"
bingwall_runtime_init

echo $$ > "$BING_WD_PID" 2>/dev/null
bingwall_log "watchdog start pid=$$"

fail_logged=0
disabled_count=0
while true; do
    bingwall_sleep 15
    if ! bingwall_enabled; then
        disabled_count=$((disabled_count + 1))
        if [ "$disabled_count" -ge 40 ]; then
            bingwall_log "watchdog: disabled for 10 min, exit"
            exit 0
        fi
        continue
    fi
    disabled_count=0
    if ! bingwall_daemon_alive >/dev/null 2>&1; then
        if bingwall_restart_daemon; then
            bingwall_log "watchdog: daemon restarted"
            fail_logged=0
        else
            now=$(date +%s)
            if [ "$fail_logged" = "0" ] || [ $((now - fail_logged)) -ge 300 ]; then
                bingwall_log "watchdog: restart failed (still retrying every 15s)"
                fail_logged=$now
            fi
        fi
    fi
done
