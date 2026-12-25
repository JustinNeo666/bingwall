#!/system/bin/sh
# BingWall - customize.sh, sourced by the Magisk module installer.
# Do NOT call exit here (the installer continues afterwards).

ui_print "- BingWall 必应每日壁纸 | BingWall daily Bing wallpaper"
ui_print "- 每天 0 点把必应首页美图（4K）设为主屏 + 锁屏壁纸 | Sets the Bing homepage 4K image as the home and lock screen wallpaper every day at 00:00"

APK="$MODPATH/bin/BingWall.apk"
if [ -f "$APK" ]; then
    if [ "$BOOTMODE" = "true" ]; then
        ui_print "- 安装壁纸服务 App | Installing the wallpaper service app"
        pm install -r -g "$APK" >/dev/null 2>&1 ||
            /system/bin/pm install -r -g "$APK" >/dev/null 2>&1 ||
            pm install -r "$APK" >/dev/null 2>&1 ||
            /system/bin/pm install -r "$APK" >/dev/null 2>&1
        if pm path com.bingwall >/dev/null 2>&1 ||
            /system/bin/pm path com.bingwall >/dev/null 2>&1; then
            ui_print "  ✓ App 已安装 | App installed"
            # schedule the 00:00 alarm and start the first refresh in background
            /system/bin/content call --user 0 --uri content://com.bingwall.provider \
                --method schedule >/dev/null 2>&1
            (
                /system/bin/content call --user 0 --uri content://com.bingwall.provider \
                    --method update --arg force >/dev/null 2>&1
            ) &
            ui_print "- 已开始首次壁纸更新（后台下载，约 10~30 秒） | First wallpaper update started in the background (about 10–30 seconds)"
        else
            ui_print "  ! App 安装失败，开机会自动重试 | App installation failed; it will be retried automatically at boot"
        fi
    else
        ui_print "- Recovery 模式：App 将在开机后自动安装 | Recovery mode: the app will be installed automatically after boot"
    fi
else
    ui_print "  ! zip 中没有 App，模块无法工作 | No app in the zip; the module cannot work"
fi

# Permissions inside the module dir.
set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm_recursive "$MODPATH/scripts" 0 0 0755 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/action.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755
[ -f "$MODPATH/bin/BingWall.apk" ] && set_perm "$MODPATH/bin/BingWall.apk" 0 0 0644

# Runtime directory for logs / config / pid files.
mkdir -p /data/adb/bingwall 2>/dev/null
chmod 755 /data/adb/bingwall 2>/dev/null

ui_print "- 完成后重启手机生效 | Reboot to apply"
ui_print "- Magisk 模块页点「操作」可立即刷新并查看状态 | Tap Action on the Magisk module page to refresh immediately and view status"

# keep the installer happy: a sourced customize.sh must not end with a failing command
true
