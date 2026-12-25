#!/system/bin/sh
# ---------------------------------------------------------------------------
# BingWall Magisk module - shared shell helpers (Magisk busybox ash).
#
# Design notes:
#  * The APP is the primary updater: it owns the exact AlarmManager alarm that
#    wakes the device at 00:00 and it sets the wallpaper itself (public API).
#  * This module daemon is the safety net: it keeps the app installed and
#    whitelisted, re-triggers the update when today's image is missing (boot,
#    screen-on, 00:00 window) and keeps itself alive via a watchdog.
# ---------------------------------------------------------------------------

BING_PKG="com.bingwall"
BING_PROVIDER="content://com.bingwall.provider"
BING_MODID="bingwall"
BING_RUNTIME="/data/adb/bingwall"
BING_LOG="$BING_RUNTIME/module.log"
BING_CONFIG="$BING_RUNTIME/config.conf"
BING_PID="$BING_RUNTIME/daemon.pid"
BING_WD_PID="$BING_RUNTIME/watchdog.pid"
BING_LAST_TRIGGER="$BING_RUNTIME/last_trigger"
BING_STATE_FILE="/data/data/$BING_PKG/files/state.properties"

# --------------------------------------------------------------------------
# basic helpers
# --------------------------------------------------------------------------

bingwall_moddir() {
    if [ -n "$MODDIR" ] && [ -f "$MODDIR/module.prop" ]; then
        (cd "$MODDIR" 2>/dev/null && pwd) && return 0
    fi
    echo "/data/adb/modules/$BING_MODID"
}

bingwall_sleep() {
    if [ -x /data/adb/magisk/busybox ]; then
        /data/adb/magisk/busybox sleep "$@"
    elif [ -x /data/adb/ksu/bin/busybox ]; then
        /data/adb/ksu/bin/busybox sleep "$@"
    elif [ -x /system/bin/toybox ]; then
        /system/bin/toybox sleep "$@"
    else
        sleep "$@"
    fi
}

bingwall_runtime_init() {
    mkdir -p "$BING_RUNTIME" 2>/dev/null
    chmod 755 "$BING_RUNTIME" 2>/dev/null
    [ -f "$BING_CONFIG" ] || {
        {
            echo "# BingWall module config (magisk daemon side)"
            echo "# ENABLED=1  -> daemon active; set 0 to disable the safety net"
            echo "ENABLED=1"
            echo "# CHECK_INTERVAL=60 -> daemon loop interval (seconds)"
            echo "CHECK_INTERVAL=60"
        } > "$BING_CONFIG" 2>/dev/null
    }
    touch "$BING_LOG" 2>/dev/null
}

bingwall_log() {
    mkdir -p "$BING_RUNTIME" 2>/dev/null
    echo "$(date '+%F %T') $*" >> "$BING_LOG" 2>/dev/null
    sz=$(wc -c < "$BING_LOG" 2>/dev/null)
    case "$sz" in
        ''|*[!0-9]*) sz=0 ;;
    esac
    if [ "$sz" -gt 262144 ]; then
        tail -n 1500 "$BING_LOG" > "$BING_LOG.tmp" 2>/dev/null &&
            mv -f "$BING_LOG.tmp" "$BING_LOG" 2>/dev/null
    fi
}

bingwall_cfg() {
    # bingwall_cfg KEY DEFAULT
    v=""
    if [ -f "$BING_CONFIG" ]; then
        v=$(grep -E "^$1=" "$BING_CONFIG" 2>/dev/null | tail -n 1 | cut -d= -f2-)
    fi
    [ -n "$v" ] || v="$2"
    echo "$v"
}

bingwall_enabled() {
    [ "$(bingwall_cfg ENABLED 1)" = "1" ]
}

bingwall_pgrep() {
    # $1 = fixed substring of the command line.
    # /proc scan instead of `ps -o ARGS` (toybox ps does not support ARGS).
    for p in /proc/[0-9]*; do
        [ -r "$p/cmdline" ] || continue
        cmd=$(tr '\0' ' ' < "$p/cmdline" 2>/dev/null)
        case "$cmd" in
            *"$1"*) echo "${p#/proc/}" ;;
        esac
    done
}

bingwall_kill_pat() {
    for pid in $(bingwall_pgrep "$1"); do
        kill -9 "$pid" 2>/dev/null
    done
}

# --------------------------------------------------------------------------
# app management
# --------------------------------------------------------------------------

bingwall_apk_path() {
    echo "$(bingwall_moddir)/bin/BingWall.apk"
}

bingwall_app_installed() {
    pm path "$BING_PKG" >/dev/null 2>&1 && return 0
    /system/bin/pm path "$BING_PKG" >/dev/null 2>&1 && return 0
    cmd package path "$BING_PKG" >/dev/null 2>&1 && return 0
    return 1
}

bingwall_app_version() {
    d=$(dumpsys package "$BING_PKG" 2>/dev/null | grep -m1 'versionCode=')
    echo "$d" | sed -n 's/.*versionCode=\([0-9][0-9]*\).*/\1/p'
}

bingwall_module_version() {
    md=$(bingwall_moddir)
    sed -n 's/^versionCode=//p' "$md/module.prop" 2>/dev/null | head -n 1
}

bingwall_install_app() {
    apk=$(bingwall_apk_path)
    [ -f "$apk" ] || {
        bingwall_log "install: apk missing: $apk"
        return 1
    }
    bingwall_log "install: pm install -r -g $apk"
    pm install -r -g "$apk" >/dev/null 2>&1 ||
        /system/bin/pm install -r -g "$apk" >/dev/null 2>&1 ||
        pm install -r "$apk" >/dev/null 2>&1 ||
        /system/bin/pm install -r "$apk" >/dev/null 2>&1
    bingwall_sleep 2
    bingwall_app_installed
}

bingwall_ensure_app() {
    if ! bingwall_app_installed; then
        bingwall_install_app && bingwall_log "install: ok" || {
            bingwall_log "install: failed"
            return 1
        }
    fi
    cur=$(bingwall_app_version)
    want=$(bingwall_module_version)
    if [ -n "$cur" ] && [ -n "$want" ] && [ "$cur" != "$want" ]; then
        bingwall_log "install: app versionCode $cur != module $want, updating"
        bingwall_install_app
    fi
    bingwall_app_installed
}

# --------------------------------------------------------------------------
# OEM power management: whitelists / appops (best effort, all optional)
# --------------------------------------------------------------------------

bingwall_configure_app() {
    # 1) exact alarm appop (only exists on Android 12+; harmless error below)
    cmd appops set "$BING_PKG" SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1
    # 2) background execution appops
    cmd appops set "$BING_PKG" RUN_IN_BACKGROUND allow >/dev/null 2>&1
    cmd appops set "$BING_PKG" RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1
    # Put the app in the highest standby bucket (doze whitelist also does this,
    # but keep it explicit for OEM ROMs that re-bucket apps).
    /system/bin/am set-standby-bucket "$BING_PKG" active >/dev/null 2>&1
    # 3) battery optimisation / Doze whitelist
    dumpsys deviceidle whitelist +"$BING_PKG" >/dev/null 2>&1 ||
        cmd deviceidle whitelist +"$BING_PKG" >/dev/null 2>&1
    # 4) Xiaomi/Redmi autostart hint (only logged; cannot be changed reliably)
    if [ -n "$(pm path com.miui.securitycenter 2>/dev/null)" ]; then
        bingwall_log "hint: MIUI/HyperOS detected - please allow autostart + no battery restriction for com.bingwall"
    fi
    bingwall_log "configure: appops + doze whitelist requested"
}

# --------------------------------------------------------------------------
# talking to the app (ContentProvider first, broadcast as fallback)
# --------------------------------------------------------------------------

bingwall_provider_call() {
    # $1=method $2=arg(or empty)
    method="$1"
    arg="$2"
    if [ -n "$arg" ]; then
        /system/bin/content call --user 0 --uri "$BING_PROVIDER" \
            --method "$method" --arg "$arg" 2>&1
    else
        /system/bin/content call --user 0 --uri "$BING_PROVIDER" \
            --method "$method" 2>&1
    fi
}

bingwall_provider_ok() {
    # $1 = provider output
    echo "$1" | grep -q 'ok=true'
}

bingwall_trigger_update() {
    # $1 = "force" for forced re-apply, anything else = normal
    force="$1"
    if [ "$force" = "force" ]; then
        out=$(bingwall_provider_call update force)
    else
        out=$(bingwall_provider_call update "")
    fi
    echo "$out"
    rm -f "$BING_RUNTIME/state.cache" 2>/dev/null
    if bingwall_provider_ok "$out"; then
        return 0
    fi
    case "$out" in
        *"ok="*)
            # Provider answered (ok=false: network/retry situation). Do NOT fire
            # the broadcast fallback - that would run a second full update.
            bingwall_log "provider reported failure (ok=false), skip broadcast fallback"
            return 1
            ;;
    esac
    bingwall_log "provider unreachable, trying explicit broadcast"
    /system/bin/am broadcast -a com.bingwall.action.UPDATE -n "$BING_PKG/.UpdateReceiver" \
        --include-stopped-packages >/dev/null 2>&1 ||
        /system/bin/am broadcast -a com.bingwall.action.UPDATE -n "$BING_PKG/.UpdateReceiver" \
            >/dev/null 2>&1
    bingwall_sleep 3
    rm -f "$BING_RUNTIME/state.cache" 2>/dev/null
    applied=$(bingwall_state_get appliedDate)
    [ "$applied" = "$(bingwall_today)" ]
}

bingwall_schedule_app() {
    # (Re)create the daily 00:00:03 alarm inside the app. If the app process is
    # blocked/force-stopped, fall back to the explicit broadcast which can still
    # start it (FLAG_INCLUDE_STOPPED_PACKAGES).
    out=$(bingwall_provider_call schedule)
    if bingwall_provider_ok "$out" && echo "$out" | grep -q 'nextAlarmText=[0-9]'; then
        return 0
    fi
    bingwall_log "schedule: provider unavailable, trying broadcast"
    /system/bin/am broadcast -a com.bingwall.action.SCHEDULE -n "$BING_PKG/.UpdateReceiver" \
        --include-stopped-packages >/dev/null 2>&1 ||
        /system/bin/am broadcast -a com.bingwall.action.SCHEDULE -n "$BING_PKG/.UpdateReceiver" \
            >/dev/null 2>&1
    bingwall_sleep 2
    bingwall_provider_call status | grep -q 'nextAlarmText=[0-9]'
}

bingwall_cfg_set() {
    # $1 = key, $2 = value
    mkdir -p "$BING_RUNTIME" 2>/dev/null
    if [ -f "$BING_CONFIG" ] && grep -q "^$1=" "$BING_CONFIG" 2>/dev/null; then
        sed -i "s|^$1=.*$|$1=$2|" "$BING_CONFIG" 2>/dev/null
    else
        echo "$1=$2" >> "$BING_CONFIG" 2>/dev/null
    fi
}

# --------------------------------------------------------------------------
# state (read the app's private state file, fall back to the provider)
# --------------------------------------------------------------------------

bingwall_state_get() {
    # prints a state key's value: bingwall_state_get appliedDate
    key="$1"
    if [ -r "$BING_STATE_FILE" ]; then
        v=$(sed -n "s/^$key=//p" "$BING_STATE_FILE" 2>/dev/null | head -n 1)
        if [ -n "$v" ]; then
            echo "$v"
            return 0
        fi
    fi
    # Fallback: ask the app's ContentProvider, but cache the answer for 5 min so
    # the daemon does not wake the app process on every single loop iteration.
    cache="$BING_RUNTIME/state.cache"
    now=$(date +%s)
    ts=""
    [ -f "$cache" ] && ts=$(sed -n '1s/^TS=//p' "$cache" 2>/dev/null)
    case "$ts" in
        ''|*[!0-9]*) ts=0 ;;
    esac
    if [ ! -f "$cache" ] || [ $((now - ts)) -gt 300 ]; then
        out=$(bingwall_provider_call status)
        {
            echo "TS=$now"
            echo "$out"
        } > "$cache.tmp" 2>/dev/null && mv -f "$cache.tmp" "$cache" 2>/dev/null
    fi
    out=$(cat "$cache" 2>/dev/null)
    echo "$out" | grep -o "$key=[^,}]*" | head -n 1 | cut -d= -f2-
}

bingwall_today() {
    date '+%Y-%m-%d'
}

# 1 = manual wallpaper mode (app state file), 0 = automatic daily refresh.
bingwall_manual_mode() {
    v=$(bingwall_state_get manual)
    [ "$v" = "1" ]
}

# --------------------------------------------------------------------------
# screen state (for "apply at next unlock/wake" catch-up)
# --------------------------------------------------------------------------

BING_BRIGHTNESS=""

BING_NO_BACKLIGHT=0

bingwall_brightness_init() {
    for f in /sys/class/backlight/*/brightness /sys/class/leds/lcd-backlight/brightness; do
        if [ -f "$f" ]; then
            BING_BRIGHTNESS="$f"
            return 0
        fi
    done
    BING_NO_BACKLIGHT=1
    bingwall_log "screen: no readable backlight node, assume awake (skip dumpsys polling)"
    return 1
}

bingwall_screen_on() {
    if [ -n "$BING_BRIGHTNESS" ] && [ -r "$BING_BRIGHTNESS" ]; then
        b=$(cat "$BING_BRIGHTNESS" 2>/dev/null)
        case "$b" in
            ''|*[!0-9]*) ;;
            0) return 1 ;;
            *) return 0 ;;
        esac
    fi
    if [ "$BING_NO_BACKLIGHT" = "1" ]; then
        # The daemon is executing, so the device is awake; avoid dumpsys per loop.
        return 0
    fi
    w=$(dumpsys power 2>/dev/null | grep -m1 'mWakefulness=')
    case "$w" in
        *Awake*) return 0 ;;
        *) return 1 ;;
    esac
}

# --------------------------------------------------------------------------
# process management / detachment (Magisk reaps plain background children on
# some ROMs, so enter init's mount ns and setsid like the known-good modules)
# --------------------------------------------------------------------------

bingwall_daemon_alive() {
    if [ -f "$BING_PID" ]; then
        pid=$(cat "$BING_PID" 2>/dev/null)
        if [ -n "$pid" ] && [ -r "/proc/$pid/cmdline" ]; then
            tr '\0' ' ' < "/proc/$pid/cmdline" 2>/dev/null | grep -q 'scripts/daemon.sh' && {
                echo "$pid"
                return 0
            }
        fi
    fi
    pid=$(bingwall_pgrep "scripts/daemon.sh" | head -n 1)
    [ -n "$pid" ] && echo "$pid" && return 0
    return 1
}

bingwall_restart_daemon() {
    md=$(bingwall_moddir)
    bingwall_kill_pat "bingwall/scripts/daemon.sh"
    rm -f "$BING_PID" 2>/dev/null
    bingwall_spawn_detached "$md" "$md/scripts/daemon.sh" daemon
    bingwall_sleep 1
    bingwall_daemon_alive >/dev/null 2>&1
}

bingwall_start_watchdog() {
    md=$(bingwall_moddir)
    [ -n "$(bingwall_pgrep 'bingwall/scripts/watchdog.sh')" ] && return 0
    bingwall_spawn_detached "$md" "$md/scripts/watchdog.sh" watchdog
}

bingwall_spawn_detached() {
    # $1 = moddir, $2 = script, $3 = tag
    md="$1"
    script="$2"
    tag="$3"
    starter="/data/local/tmp/bingwall_detach_$tag.sh"
    mkdir -p "$BING_RUNTIME" 2>/dev/null
    cat > "$starter" <<EOF
#!/system/bin/sh
export MODDIR="$md"
export BING_DAEMONIZED=1
export PATH=/system/bin:/system/xbin:/product/bin:/vendor/bin:/data/adb/magisk
cd / 2>/dev/null || true
if [ -x /system/bin/setsid ]; then
    exec /system/bin/setsid /system/bin/sh "$script"
fi
if [ -x /data/adb/magisk/busybox ]; then
    exec /data/adb/magisk/busybox setsid /system/bin/sh "$script"
fi
exec /system/bin/sh "$script"
EOF
    chmod 755 "$starter" 2>/dev/null
    if [ -x /system/bin/nsenter ] && [ -r /proc/1/ns/mnt ]; then
        /system/bin/nsenter -t 1 -m -- /system/bin/sh -c \
            "/system/bin/sh '$starter' </dev/null >>'$BING_LOG' 2>&1 &" 2>/dev/null
    else
        /system/bin/sh "$starter" </dev/null >>"$BING_LOG" 2>&1 &
    fi
    bingwall_sleep 1
    rm -f "$starter" 2>/dev/null
}

# --------------------------------------------------------------------------
# status output (used by action.sh and the CLI)
# --------------------------------------------------------------------------

bingwall_print_status() {
    md=$(bingwall_moddir)
    today=$(bingwall_today)
    applied=$(bingwall_state_get appliedDate)
    st=$(bingwall_provider_call status)

    echo "模块: BingWall 必应每日壁纸 | Module: BingWall daily Bing wallpaper"
    echo "模块目录: $md | Module directory: $md"
    if bingwall_enabled; then
        echo "守护: 已启用 | Daemon: enabled"
    else
        echo "守护: 已禁用 | Daemon: disabled"
    fi
    if bingwall_daemon_alive >/dev/null 2>&1; then
        echo "守护进程: 运行中 | Daemon process: running"
    else
        echo "守护进程: 未运行 | Daemon process: not running"
    fi
    if bingwall_app_installed; then
        appver=$(bingwall_app_version)
        echo "App: 已安装 (versionCode $appver) | App: installed (versionCode $appver)"
    else
        echo "App: 未安装 | App: not installed"
    fi
    echo "今天: $today | Today: $today"
    if [ "$applied" = "$today" ]; then
        echo "今日壁纸: 已更新 ($applied) | Today's wallpaper: updated ($applied)"
    else
        applied_cn="${applied:-无}"
        applied_en="${applied:-none}"
        echo "今日壁纸: 未更新 (最后成功: $applied_cn) | Today's wallpaper: not updated (last success: $applied_en)"
    fi
    next=$(echo "$st" | grep -o 'nextAlarmText=[^,}]*' | head -n 1 | cut -d= -f2-)
    [ -n "$next" ] && echo "下次定时: $next | Next scheduled: $next"
    mode=$(echo "$st" | grep -o 'mode=[^,}]*' | head -n 1 | cut -d= -f2-)
    [ -n "$mode" ] && echo "画质模式: $mode | Quality mode: $mode"
    mm=$(bingwall_state_get manual)
    if [ "$mm" = "1" ]; then
        echo "壁纸模式: 手动选择（固定/随机轮换） | Wallpaper mode: manual selection (fixed/random rotation)"
    else
        echo "壁纸模式: 自动（每日 0 点必应） | Wallpaper mode: automatic (Bing daily at 00:00)"
    fi
    rw=$(echo "$st" | grep -o 'width=[0-9][0-9]*' | head -n 1 | cut -d= -f2-)
    rh=$(echo "$st" | grep -o 'height=[0-9][0-9]*' | head -n 1 | cut -d= -f2-)
    [ -n "$rw" ] && [ -n "$rh" ] && echo "当前分辨率: ${rw}x${rh} | Current resolution: ${rw}x${rh}"
    err=$(echo "$st" | grep -o 'lastError=[^,}]*' | head -n 1 | cut -d= -f2-)
    case "$err" in
        *"="*) err="" ;;
    esac
    [ -n "$err" ] && echo "最近错误: $err | Latest error: $err"
    if echo "$st" | grep -q 'doze'; then
        :
    fi
    b=$(dumpsys deviceidle whitelist 2>/dev/null | grep -c "$BING_PKG")
    case "$b" in
        ''|0) echo "电池优化白名单: 否（守护会重试） | Battery optimisation whitelist: no (the daemon will retry)" ;;
        *) echo "电池优化白名单: 是 | Battery optimisation whitelist: yes" ;;
    esac
    echo "日志: $BING_LOG | Log: $BING_LOG"
}
