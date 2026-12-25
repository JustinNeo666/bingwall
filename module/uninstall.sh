#!/system/bin/sh
# BingWall - executed by Magisk when the module is removed.
MODDIR=${0%/*}
[ -f "$MODDIR/module.prop" ] || MODDIR=/data/adb/modules/bingwall
. "$MODDIR/scripts/lib.sh" 2>/dev/null

# 1) stop daemons / watchdog immediately
bingwall_kill_pat "scripts/daemon.sh" 2>/dev/null
bingwall_kill_pat "scripts/watchdog.sh" 2>/dev/null
bingwall_kill_pat "scripts/boot.sh" 2>/dev/null
bingwall_kill_pat "bingwall_detach_" 2>/dev/null
rm -f /data/local/tmp/bingwall_detach_*.sh 2>/dev/null

# 2) uninstall the helper app. pm is often not usable at module-removal time
#    (very early boot), so try now and also arm a deferred cleanup via
#    /data/adb/service.d which runs in late_start when PackageManager is ready.
export PATH=/system/bin:/system/xbin:/product/bin:/vendor/bin:$PATH
/system/bin/pm uninstall --user 0 com.bingwall >/dev/null 2>&1
/system/bin/pm uninstall com.bingwall >/dev/null 2>&1
cmd package uninstall --user 0 com.bingwall >/dev/null 2>&1

if /system/bin/pm path com.bingwall >/dev/null 2>&1; then
    mkdir -p /data/adb/service.d 2>/dev/null
    cat > /data/adb/service.d/bingwall_cleanup.sh <<'EOS'
#!/system/bin/sh
# One-shot cleanup left behind by the BingWall module uninstall script.
i=0
while [ $i -lt 30 ]; do
    if /system/bin/pm path com.bingwall >/dev/null 2>&1; then
        /system/bin/pm uninstall --user 0 com.bingwall >/dev/null 2>&1
    fi
    /system/bin/pm path com.bingwall >/dev/null 2>&1 || break
    sleep 5
    i=$((i + 1))
done
rm -rf /data/adb/bingwall 2>/dev/null
if ! /system/bin/pm path com.bingwall >/dev/null 2>&1; then
    rm -rf /data/data/com.bingwall /data/user/0/com.bingwall /data/user_de/0/com.bingwall 2>/dev/null
fi
rm -f /data/adb/service.d/bingwall_cleanup.sh 2>/dev/null
EOS
    chmod 755 /data/adb/service.d/bingwall_cleanup.sh 2>/dev/null
fi

# 3) clean runtime data
rm -rf /data/adb/bingwall 2>/dev/null

exit 0
