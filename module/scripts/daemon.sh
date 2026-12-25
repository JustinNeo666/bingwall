#!/system/bin/sh
# BingWall Magisk module - safety-net daemon (root).
#
# The APP is the primary updater: its exact AlarmManager alarm wakes the device
# at 00:00 and it applies the wallpaper itself. This root daemon exists to make
# sure that a missed alarm / failed download / reboot / kill does not leave the
# phone with yesterday's wallpaper:
#
#   * boot            -> boot.sh triggers a catch-up update
#   * screen on       -> if today's image is still missing, trigger the app
#   * 00:00 - 02:00   -> poll every ~90 s and trigger while still missing
#   * awake daytime   -> retry every ~15 min while still missing
#   * every 30 min    -> re-assert Doze whitelist / appops / app install
if [ -z "$BING_DAEMONIZED" ]; then
    MODDIR="${MODDIR:-/data/adb/modules/bingwall}"
    [ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
    . "$MODDIR/scripts/lib.sh"
    bingwall_runtime_init
    bingwall_spawn_detached "$MODDIR" "$MODDIR/scripts/daemon.sh" daemon
    exit 0
fi

MODDIR="${MODDIR:-/data/adb/modules/bingwall}"
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh"
bingwall_runtime_init

echo $$ > "$BING_PID" 2>/dev/null
bingwall_log "daemon start pid=$$ interval=$(bingwall_cfg CHECK_INTERVAL 60)s"
bingwall_brightness_init
bingwall_ensure_app
if bingwall_schedule_app; then
    echo "$(bingwall_today)" > "$BING_RUNTIME/last_sched" 2>/dev/null
fi
bingwall_configure_app

last_on=0
last_maintenance=0
last_trigger=0
interval=$(bingwall_cfg CHECK_INTERVAL 60)
case "$interval" in
    ''|*[!0-9]*) interval=60 ;;
esac
[ "$interval" -ge 15 ] 2>/dev/null || interval=60

while true; do
    if ! bingwall_enabled; then
        bingwall_log "daemon: disabled, exit"
        rm -f "$BING_PID" 2>/dev/null
        exit 0
    fi

    now=$(date +%s)
    today=$(bingwall_today)
    applied=$(bingwall_state_get appliedDate)

    # Periodic maintenance: app present/updated, whitelists, alarm scheduled.
    if [ $((now - last_maintenance)) -ge 1800 ]; then
        before=$(bingwall_app_version)
        bingwall_ensure_app
        after=$(bingwall_app_version)
        if [ -n "$after" ] && [ "$before" != "$after" ]; then
            bingwall_log "daemon: app (re)installed ($before -> $after), scheduling alarm"
            bingwall_schedule_app
        fi
        bingwall_configure_app
        # Re-assert the alarm chain every 30 min: recovers from a lost/cancelled
        # alarm (e.g. force-stop) as soon as the app can be reached again.
        bingwall_schedule_app >/dev/null 2>&1
        last_maintenance=$now
    fi

    need=0
    if ! bingwall_manual_mode; then
        [ "$applied" != "$today" ] && need=1
    fi

    on=0
    bingwall_screen_on && on=1

    # Screen just turned on: good moment for the "next wake" catch-up.
    if [ "$on" = "1" ] && [ "$last_on" = "0" ]; then
        # Repair the app's daily alarm once per day (e.g. if an earlier update
        # failure or a force-stop dropped the alarm chain).
        if [ "$(cat "$BING_RUNTIME/last_sched" 2>/dev/null)" != "$today" ]; then
            if bingwall_schedule_app; then
                echo "$today" > "$BING_RUNTIME/last_sched" 2>/dev/null
                bingwall_log "daemon: daily alarm re-armed for $today"
            fi
        fi
        if [ "$need" = "1" ]; then
            bingwall_log "daemon: screen-on while today's image missing (applied=${applied:-none}), trigger"
            bingwall_trigger_update "" >/dev/null 2>&1
            applied=$(bingwall_state_get appliedDate)
            last_trigger=$now
            [ "$applied" = "$today" ] && need=0
        fi
    fi

    # Midnight window: the image just changed. Stay out of the way while the app
    # is already retrying (its own alarm chain), otherwise nudge every 5 min.
    hh=$(date '+%H')
    if [ "$need" = "1" ] && { [ "$hh" = "00" ] || [ "$hh" = "01" ]; }; then
        retry_n=$(bingwall_state_get retryCount)
        attempt_ms=$(bingwall_state_get lastAttemptAt)
        case "$retry_n" in ''|*[!0-9]*) retry_n=0 ;; esac
        case "$attempt_ms" in ''|*[!0-9]*) attempt_ms=0 ;; esac
        attempt_age=$((now - attempt_ms / 1000))
        in_retry=0
        if [ "$retry_n" -gt 0 ] && [ "$retry_n" -le 15 ] && [ "$attempt_age" -lt 600 ]; then
            in_retry=1
        fi
        if [ "$in_retry" = "0" ] && [ $((now - last_trigger)) -ge 300 ]; then
            bingwall_log "daemon: midnight window (${hh}:xx) trigger, applied=${applied:-none} retry=${retry_n}"
            bingwall_trigger_update "" >/dev/null 2>&1
            applied=$(bingwall_state_get appliedDate)
            last_trigger=$now
            [ "$applied" = "$today" ] && need=0
        fi
    fi

    # Early-morning recovery window (06:00-08:59): phone may be awake briefly,
    # ROM night restrictions may already be gone, user not unlocked yet.
    if [ "$need" = "1" ] && { [ "$hh" = "06" ] || [ "$hh" = "07" ] || [ "$hh" = "08" ]; }; then
        if [ $((now - last_trigger)) -ge 300 ]; then
            bingwall_log "daemon: morning window (${hh}:xx) trigger, applied=${applied:-none}"
            bingwall_trigger_update "" >/dev/null 2>&1
            applied=$(bingwall_state_get appliedDate)
            last_trigger=$now
            [ "$applied" = "$today" ] && need=0
        fi
    fi

    # Daytime recovery while the screen is on (network was down, alarm missed...).
    if [ "$need" = "1" ] && [ "$on" = "1" ] && [ $((now - last_trigger)) -ge 900 ]; then
        bingwall_log "daemon: retry while awake, applied=${applied:-none}"
        bingwall_trigger_update "" >/dev/null 2>&1
        applied=$(bingwall_state_get appliedDate)
        last_trigger=$now
        [ "$applied" = "$today" ] && need=0
    fi

    last_on=$on
    bingwall_sleep "$interval"
done
