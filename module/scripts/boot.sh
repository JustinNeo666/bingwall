#!/system/bin/sh
# BingWall Magisk module - boot worker (spawned detached by service.sh).
MODDIR="${MODDIR:-/data/adb/modules/bingwall}"
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh"
bingwall_runtime_init

bingwall_log "boot worker start pid=$$"

# Wait for Android to finish booting (PackageManager / settings ready).
i=0
while [ $i -lt 120 ]; do
    [ "$(getprop sys.boot_completed 2>/dev/null)" = "1" ] && break
    bingwall_sleep 2
    i=$((i + 1))
done
bingwall_sleep 6
bingwall_log "boot_completed=$(getprop sys.boot_completed 2>/dev/null)"

if ! bingwall_enabled; then
    bingwall_log "boot worker: daemon disabled in config, exit"
    exit 0
fi

# Make sure the helper app exists / is up to date, and schedule its alarm.
bingwall_ensure_app
bingwall_schedule_app
bingwall_configure_app

# Safety net processes.
bingwall_start_watchdog
bingwall_restart_daemon

# Immediate catch-up: if the device was off at 00:00, apply today's image now.
if bingwall_manual_mode; then
    bingwall_log "boot worker: manual mode, skip auto catch-up"
else
    bingwall_log "boot worker: initial catch-up"
    bingwall_trigger_update "" >/dev/null 2>&1
fi
bingwall_log "boot worker done (today=$(bingwall_today) applied=$(bingwall_state_get appliedDate))"
exit 0
