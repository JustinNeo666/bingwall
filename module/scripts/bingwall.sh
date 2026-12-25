#!/system/bin/sh
# BingWall 命令行工具
#
#   su -c 'sh /data/adb/modules/bingwall/scripts/bingwall.sh status'
#   su -c 'sh .../bingwall.sh update'          # 立即更新（若今天已更新则跳过）
#   su -c 'sh .../bingwall.sh update force'    # 强制重新设置今天的壁纸
#   su -c 'sh .../bingwall.sh mode screen|original|portrait1080'
#   su -c 'sh .../bingwall.sh log [行数]'
#   su -c 'sh .../bingwall.sh enable|disable'
#   su -c 'sh .../bingwall.sh restart'
#   su -c 'sh .../bingwall.sh selftest'
MODDIR=${0%/*}
[ -f "$MODDIR/../module.prop" ] && MODDIR=$(cd "$MODDIR/.." && pwd)
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh"
bingwall_runtime_init

usage() {
    echo "用法: bingwall.sh <命令>"
    echo "  status                         显示状态"
    echo "  update [force]                 立即更新（force=强制重设）"
    echo "  mode screen|original|portrait1080   切换画质模式（下次更新生效）"
    echo "  log [n]                        查看模块日志（默认 30 行）"
    echo "  enable | disable               启用/停用守护与自动补更"
    echo "  restart                        重启守护进程"
    echo "  carousel off|on                小米 MIUI/HyperOS：停用/恢复「锁屏画报」"
    echo "  selftest                       自检"
}

cmd="$1"
[ -n "$2" ] && shift
case "$cmd" in
    status)
        bingwall_print_status
        ;;
    update)
        force="$1"
        if [ "$force" = "force" ]; then
            echo "强制更新中…"
        else
            echo "更新中…"
        fi
        bingwall_trigger_update "$force"
        bingwall_sleep 2
        echo ""
        bingwall_print_status
        ;;
    mode)
        m="$1"
        case "$m" in
            screen|original|portrait1080)
                out=$(/system/bin/content call --user 0 --uri "$BING_PROVIDER" \
                    --method mode --arg "$m" 2>&1)
                echo "$out"
                bingwall_log "cli: mode=${m}"
                ;;
            *)
                echo "用法: bingwall.sh mode screen|original|portrait1080"
                exit 2
                ;;
        esac
        ;;
    log)
        n="$1"
        case "$n" in
            ''|*[!0-9]*) n=30 ;;
        esac
        tail -n "$n" "$BING_LOG"
        ;;
    enable)
        bingwall_cfg_set ENABLED 1
        bingwall_restart_daemon
        bingwall_start_watchdog
        bingwall_schedule_app
        echo "已启用（守护进程已重启）"
        ;;
    disable)
        bingwall_cfg_set ENABLED 0
        # stop the watchdog first so it cannot restart the daemon mid-kill
        bingwall_kill_pat "bingwall/scripts/watchdog.sh"
        bingwall_kill_pat "bingwall/scripts/daemon.sh"
        echo "已停用（App 的 0 点定时闹钟仍保持；如需彻底停用请禁用整个模块）"
        ;;
    restart)
        if bingwall_restart_daemon; then
            bingwall_start_watchdog
            echo "守护进程已重启"
        else
            echo "重启失败，见日志：$BING_LOG"
        fi
        ;;
    carousel)
        # 小米 MIUI/HyperOS 的「锁屏画报」会在亮屏时替换锁屏壁纸，可选用此命令停用。
        sub="$1"
        case "$sub" in
            off)
                n=0
                for pkg in com.miui.android.fashiongallery com.mfashiongallery.emag; do
                    if /system/bin/pm path "$pkg" >/dev/null 2>&1; then
                        /system/bin/pm disable-user --user 0 "$pkg" >/dev/null 2>&1 &&
                            { echo "已停用锁屏画报: $pkg"; n=$((n + 1)); } ||
                            echo "停用失败: $pkg"
                    fi
                done
                [ "$n" = "0" ] && echo "未找到锁屏画报包（可能已停用或本机无此功能）"
                bingwall_log "cli: carousel off ($n package(s))"
                echo "提示：不要停用 com.miui.miwallpaper，否则锁屏壁纸功能会异常。"
                ;;
            on)
                for pkg in com.miui.android.fashiongallery com.mfashiongallery.emag; do
                    /system/bin/pm enable --user 0 "$pkg" >/dev/null 2>&1 && echo "已恢复: $pkg"
                done
                bingwall_log "cli: carousel on"
                ;;
            *)
                echo "用法: bingwall.sh carousel off|on   （仅小米 MIUI/HyperOS）"
                ;;
        esac
        ;;
    selftest)
        echo "== BingWall 自检 =="
        ok=0
        bad=0
        chk() {
            # $1=描述 $2=0/1
            if [ "$2" = "0" ]; then
                echo "  [OK]   $1"
                ok=$((ok + 1))
            else
                echo "  [FAIL] $1"
                bad=$((bad + 1))
            fi
        }
        bingwall_app_installed
        chk "App 已安装 (com.bingwall)" $?
        av=$(bingwall_app_version)
        [ -n "$av" ]
        chk "App 版本号可读: ${av:-无}" $?
        st=$(bingwall_provider_call status)
        echo "$st" | grep -q 'ok=true'
        chk "App ContentProvider 可访问" $?
        nexttxt=$(echo "$st" | grep -o 'nextAlarmText=[^,}]*' | head -n 1 | cut -d= -f2-)
        case "$nexttxt" in
            *" 00:00:"*) chk "0 点定时闹钟已设置: $nexttxt" 0 ;;
            *) chk "0 点定时闹钟未设置: ${nexttxt:-无}" 1 ;;
        esac
        dumpsys deviceidle whitelist 2>/dev/null | grep -q "$BING_PKG"
        chk "已在电池优化(Doze)白名单中" $?
        a=$(cmd appops get "$BING_PKG" SCHEDULE_EXACT_ALARM 2>/dev/null)
        case "$a" in
            *allow*) chk "精确闹钟 appop = allow" 0 ;;
            '') chk "精确闹钟 appop（系统<12 无需）" 0 ;;
            *) chk "精确闹钟 appop: $a" 1 ;;
        esac
        bingwall_screen_on
        s=$?
        if [ "$s" = "0" ]; then
            echo "  [INFO] 当前点亮屏（可触发亮屏补更）"
        else
            echo "  [INFO] 当前熄屏"
        fi
        applied=$(bingwall_state_get appliedDate)
        today=$(bingwall_today)
        if [ "$applied" = "$today" ]; then
            echo "  [INFO] 今日壁纸已更新 ($applied)"
        else
            echo "  [INFO] 今日壁纸尚未更新（最后成功: ${applied:-无}），守护会在 0 点窗口/亮屏时补更"
        fi
        bingwall_daemon_alive >/dev/null 2>&1
        chk "守护进程运行中" $?
        echo "  [INFO] 模块日志: $BING_LOG"
        echo "  [INFO] 结果: OK=$ok FAIL=$bad"
        [ "$bad" = "0" ] || exit 1
        ;;
    ''|-h|--help|help)
        usage
        ;;
    *)
        echo "未知命令: $cmd"
        usage
        exit 2
        ;;
esac
