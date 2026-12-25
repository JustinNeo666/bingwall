package com.bingwall;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Sets the static wallpaper on the requested target(s).
 *
 * Prefers {@link WallpaperManager#setStream(InputStream, android.graphics.Rect, boolean, int)}
 * so the original JPEG bytes are handed to the system (no re-encode, no huge
 * ARGB bitmap in our heap). Falls back to decode + setBitmap for weird OEMs.
 *
 * AOSP's WallpaperManagerService can return null (i.e. WallpaperManager returns
 * 0 / no exception) when the caller is not allowed to write the wallpaper, so
 * a "no exception" is NOT proof of success. We therefore verify that a tracked
 * target's wallpaper id actually changed (or that the returned id is non-zero).
 */
public final class WallpaperSetter {

    public static final int HOME = WallpaperManager.FLAG_SYSTEM;
    public static final int LOCK = WallpaperManager.FLAG_LOCK;

    /** which = home + lock in one call (Android 7.0+). */
    public static final int WHICH = HOME | LOCK;

    /** Keep home and lock changes apart: some ROMs react badly to a combined update. */

    private WallpaperSetter() {
    }

    public static final class Outcome {
        public final String method;
        public final int returnedId;
        public final int homeIdBefore;
        public final int homeIdAfter;
        public final int lockIdBefore;
        public final int lockIdAfter;

        Outcome(String method, int returnedId, int hb, int ha, int lb, int la) {
            this.method = method;
            this.returnedId = returnedId;
            this.homeIdBefore = hb;
            this.homeIdAfter = ha;
            this.lockIdBefore = lb;
            this.lockIdAfter = la;
        }

        public String describe() {
            return "method=" + method + " ret=" + returnedId
                    + " homeId=" + homeIdBefore + "->" + homeIdAfter
                    + " lockId=" + lockIdBefore + "->" + lockIdAfter;
        }
    }

    public static Outcome setBoth(Context context, File jpeg) throws IOException {
        return set(context, jpeg, WHICH);
    }

    /** Apply one JPEG to the given target(s): HOME, LOCK or WHICH. */
    public static Outcome set(Context context, File jpeg, int which) throws IOException {
        if (which != HOME && which != LOCK) {
            which = WHICH;
        }
        if (which == WHICH) {
            return setHomeThenLock(context, jpeg);
        }
        return applyOne(context, jpeg, which);
    }

    /**
     * Apply home and lock as two separate requests.
     * The old five-second delay was removed: it did not fix OEM surface
     * glitches and only held the worker/wake-lock longer.
     */
    private static Outcome setHomeThenLock(Context context, File jpeg) throws IOException {
        Log.i("WallpaperSetter", "setting home, then lock immediately");
        Outcome home = applyOne(context, jpeg, HOME);
        Log.i("WallpaperSetter", "setting lock now");
        Outcome lock = applyOne(context, jpeg, LOCK);
        return new Outcome("split(home+lock)", lock.returnedId,
                home.homeIdBefore, home.homeIdAfter, lock.lockIdBefore, lock.lockIdAfter);
    }

    private static Outcome applyOne(Context context, File jpeg, int which) throws IOException {
        if (jpeg == null || !jpeg.isFile() || jpeg.length() <= 0) {
            throw new IOException("wallpaper file missing/empty");
        }
        if (which != HOME && which != LOCK) {
            which = WHICH;
        }
        WallpaperManager wm = WallpaperManager.getInstance(context);
        int homeBefore = safeId(wm, WallpaperManager.FLAG_SYSTEM);
        int lockBefore = safeId(wm, WallpaperManager.FLAG_LOCK);

        // ---- 1) preferred: stream the JPEG, system decodes & crops ----
        InputStream in = null;
        try {
            in = new BufferedInputStream(new FileInputStream(jpeg), 64 * 1024);
            int ret = wm.setStream(in, null, false, which);
            int homeAfter = safeId(wm, WallpaperManager.FLAG_SYSTEM);
            int lockAfter = safeId(wm, WallpaperManager.FLAG_LOCK);
            verifyApplied(context, ret, which, homeBefore, homeAfter, lockBefore, lockAfter);
            Log.i("WallpaperSetter", "setStream(" + whichName(which) + ") ok, ret=" + ret
                    + " homeId=" + homeBefore + "->" + homeAfter
                    + " lockId=" + lockBefore + "->" + lockAfter);
            warnIfLockSuspicious(which, homeBefore, homeAfter, lockBefore, lockAfter);
            return new Outcome("setStream", ret, homeBefore, homeAfter, lockBefore, lockAfter);
        } catch (Throwable t) {
            Log.w("WallpaperSetter", "setStream failed, trying bitmap fallback: "
                    + t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            Digest.close(in);
        }

        // ---- 2) fallback: decode + setBitmap (downsampled to avoid OOM) ----
        Bitmap bmp = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(jpeg.getAbsolutePath(), bounds);
            int sample = 1;
            long pixels = (long) bounds.outWidth * (long) bounds.outHeight;
            while (pixels / ((long) sample * sample) > 3_000_000L) {
                sample *= 2; // keep the decoded ARGB bitmap around/below 12 MB
            }
            for (int attempt = 0; attempt < 3 && bmp == null; attempt++) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                opts.inSampleSize = Math.max(1, sample);
                try {
                    bmp = BitmapFactory.decodeFile(jpeg.getAbsolutePath(), opts);
                } catch (OutOfMemoryError oom) {
                    Log.w("WallpaperSetter", "bitmap decode OOM at sample=" + sample
                            + ", retrying smaller");
                    sample *= 2;
                }
            }
            if (bmp == null) {
                throw new IOException("BitmapFactory could not decode " + jpeg);
            }
            int ret = wm.setBitmap(bmp, null, false, which);
            int homeAfter = safeId(wm, WallpaperManager.FLAG_SYSTEM);
            int lockAfter = safeId(wm, WallpaperManager.FLAG_LOCK);
            verifyApplied(context, ret, which, homeBefore, homeAfter, lockBefore, lockAfter);
            Log.i("WallpaperSetter", "setBitmap(" + whichName(which) + ") ok, "
                    + bmp.getWidth() + "x" + bmp.getHeight() + " ret=" + ret
                    + " homeId=" + homeBefore + "->" + homeAfter
                    + " lockId=" + lockBefore + "->" + lockAfter);
            warnIfLockSuspicious(which, homeBefore, homeAfter, lockBefore, lockAfter);
            return new Outcome("setBitmap", ret, homeBefore, homeAfter, lockBefore, lockAfter);
        } finally {
            if (bmp != null) {
                bmp.recycle();
            }
        }
    }

    private static String whichName(int which) {
        if (which == HOME) {
            return "FLAG_SYSTEM";
        }
        if (which == LOCK) {
            return "FLAG_LOCK";
        }
        return "FLAG_SYSTEM|FLAG_LOCK";
    }

    /**
     * Reject the silent no-op: AOSP returns 0 when the wallpaper service refused
     * to write (no permission / wallpaper unsupported) without throwing.
     */
    private static void verifyApplied(Context context, int returnedId, int which,
                                      int homeBefore, int homeAfter,
                                      int lockBefore, int lockAfter) throws IOException {
        if (returnedId != 0) {
            return;
        }
        boolean needHome = (which & WallpaperManager.FLAG_SYSTEM) != 0;
        boolean needLock = (which & WallpaperManager.FLAG_LOCK) != 0;
        boolean homeTracked = homeBefore >= 0 && homeAfter >= 0;
        boolean lockTracked = lockBefore >= 0 && lockAfter >= 0;
        boolean homeVerifiable = needHome && homeTracked;
        boolean lockVerifiable = needLock && lockTracked;
        if (!homeVerifiable && !lockVerifiable) {
            return; // cannot verify on this platform/OEM
        }
        boolean changed = (homeVerifiable && homeAfter != homeBefore)
                || (lockVerifiable && lockAfter != lockBefore);
        if (changed) {
            return;
        }
        throw new IOException(L10n.get(context, R.string.wallpaper_not_applied));
    }

    private static int safeId(WallpaperManager wm, int which) {
        try {
            return wm.getWallpaperId(which);
        } catch (Throwable t) {
            return -1;
        }
    }

    /**
     * On some MIUI builds the lock screen wallpaper is managed by
     * com.miui.miwallpaper and a FLAG_LOCK update may be ignored. Detect the
     * suspicious case (home id changed while lock id did not) for a combined
     * update and log it; the module README explains how to disable the
     * "锁屏画报" carousel.
     */
    private static void warnIfLockSuspicious(int which,
                                             int homeBefore, int homeAfter,
                                             int lockBefore, int lockAfter) {
        if (which != WHICH) {
            return;
        }
        if (lockBefore < 0 || lockAfter < 0) {
            return;
        }
        boolean homeChanged = homeBefore != homeAfter;
        boolean lockChanged = lockBefore != lockAfter;
        if (homeChanged && !lockChanged) {
            Log.w("WallpaperSetter", "lock wallpaper id did not change (home did): "
                    + "some MIUI/HyperOS builds ignore FLAG_LOCK; disable 锁屏画报 "
                    + "(module CLI: bingwall.sh carousel off)");
        }
    }
}
