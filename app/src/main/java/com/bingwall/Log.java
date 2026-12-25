package com.bingwall;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Tiny logger: writes to logcat AND to a file in the app private dir so that the
 * Magisk module daemon (root) can read the history with:
 *   su -c 'tail -n 100 /data/data/com.bingwall/files/bingwall.log'
 */
public final class Log {

    public static final String TAG = "BingWall";
    private static final long MAX_LOG_BYTES = 192 * 1024L;
    private static final Object LOCK = new Object();

    private static File sFile;

    private Log() {
    }

    public static void init(Context context) {
        synchronized (LOCK) {
            if (sFile == null && context != null) {
                File dir = context.getFilesDir();
                if (dir != null) {
                    sFile = new File(dir, "bingwall.log");
                }
            }
        }
    }

    public static void i(String tag, String msg) {
        android.util.Log.i(TAG, tag + ": " + msg);
        append("I", tag, msg, null);
    }

    public static void w(String tag, String msg) {
        android.util.Log.w(TAG, tag + ": " + msg);
        append("W", tag, msg, null);
    }

    public static void e(String tag, String msg) {
        e(tag, msg, null);
    }

    public static void e(String tag, String msg, Throwable t) {
        android.util.Log.e(TAG, tag + ": " + msg, t);
        append("E", tag, msg, t);
    }

    private static void append(String level, String tag, String msg, Throwable t) {
        synchronized (LOCK) {
            if (sFile == null) {
                return;
            }
            try {
                rotateIfNeededLocked();
                String line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                        + " " + level + "/" + tag + ": " + msg
                        + (t == null ? "" : (" | " + t.getClass().getSimpleName() + ": " + t.getMessage()))
                        + "\n";
                FileOutputStream fos = new FileOutputStream(sFile, true);
                try {
                    OutputStreamWriter w = new OutputStreamWriter(fos, "UTF-8");
                    w.write(line);
                    w.flush();
                } finally {
                    fos.close();
                }
            } catch (Throwable ignored) {
                // logging must never crash the updater
            }
        }
    }

    private static void rotateIfNeededLocked() {
        if (sFile.length() <= MAX_LOG_BYTES) {
            return;
        }
        File old = new File(sFile.getParentFile(), "bingwall.log.old");
        if (old.exists()) {
            //noinspection ResultOfMethodCallIgnored
            old.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        sFile.renameTo(old);
        try {
            if (!sFile.createNewFile()) {
                // keep going; append will just recreate on demand
            }
        } catch (IOException ignored) {
        }
    }
}
