package com.bingwall;

import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.util.DisplayMetrics;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The whole daily refresh pipeline:
 *   fetch Bing API -> download best quality image -> validate -> set wallpaper
 *   (home + lock) -> persist state -> reschedule.
 */
public final class Updater {

    public static final String ACTION_ALARM = "com.bingwall.action.ALARM";
    public static final String ACTION_RETRY = "com.bingwall.action.RETRY";
    public static final String ACTION_CATCHUP = "com.bingwall.action.CATCHUP";
    public static final String ACTION_UPDATE = "com.bingwall.action.UPDATE";

    private static final long MAX_IMAGE_BYTES = 24L * 1024 * 1024;
    private static final long MIN_IMAGE_BYTES = 40L * 1024;

    private static final ReentrantLock LOCK = new ReentrantLock();

    private Updater() {
    }

    public static final class Outcome {
        public final int code;
        public final boolean ok;
        public final String message;

        Outcome(int code, boolean ok, String message) {
            this.code = code;
            this.ok = ok;
            this.message = message;
        }
    }

    public static final int CODE_APPLIED = 0;
    public static final int CODE_ALREADY = 1;
    public static final int CODE_RETRY = 2;
    public static final int CODE_ERROR = 3;
    public static final int CODE_FAILED_IMAGE_NOT_UPDATED = 4;

    public static String today(Context context) {
        return Config.todayForRegion(Config.get(context).regionOrChina());
    }

    public static String nowText() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }

    /** Local date (yyyy-MM-dd) of a timestamp; used for retry-budget rollover. */
    private static String dateOf(long millis, String region) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(java.util.TimeZone.getTimeZone(Config.timeZoneForRegion(region)));
        return format.format(new Date(millis));
    }

    /**
     * @param trigger  short description for logs ("alarm", "provider", "boot", ...)
     * @param force    true = apply even if today's image was already applied
     * @param budgetMs overall time budget; the caller (BroadcastReceiver, provider)
     *                 has a limited execution window, so we must never exceed it.
     */
    public static Outcome run(Context context, String trigger, boolean force, long budgetMs) {
        Log.init(context);
        Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        File dir = app.getFilesDir();

        // Never block a BroadcastReceiver thread behind a long provider/UI run:
        // wait a few seconds, then defer the work to a catch-up alarm instead.
        boolean locked = false;
        try {
            locked = LOCK.tryLock(4000L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!locked) {
            Log.w("Updater", "another update is already running, deferring (" + trigger + ")");
            try {
                if (!Config.get(app).manualMode()) {
                    Alarms.scheduleCatchUp(app, 120_000L);
                }
            } catch (Throwable ignored) {
            }
            return new Outcome(CODE_RETRY, false, L10n.get(context, R.string.updater_prev_running));
        }

        Log.i("Updater", "=== start trigger=" + trigger + " force=" + force + " at " + nowText());
        PowerManager.WakeLock wakeLock = null;
        try {
            PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BingWall:update");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(Math.max(30_000L, budgetMs + 15_000L));
            }
            return runLocked(app, dir, trigger, force,
                    System.currentTimeMillis() + budgetMs);
        } catch (Throwable t) {
            Log.e("Updater", "fatal error", t);
            return failLocked(app, dir, t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            // Self-heal the alarm chain: whatever the outcome, make sure
            // tomorrow's 00:00 exact alarm exists again.
            try {
                Alarms.scheduleAll(app);
            } catch (Throwable ignored) {
            }
            try {
                CatchUpJobService.schedule(app);
            } catch (Throwable ignored) {
            }
            if (wakeLock != null && wakeLock.isHeld()) {
                try {
                    wakeLock.release();
                } catch (Throwable ignored) {
                }
            }
            LOCK.unlock();
        }
    }

    private static Outcome runLocked(Context context, File dir, String trigger, boolean force,
                                     long deadline) {
        Config cfg = Config.get(context);
        State st = State.load(dir);
        String region = Config.get(context).regionOrChina();
        String market = Config.marketForRegion(region);
        boolean regionChanged = !region.equals(st.region);
        String today = today(context);
        long now = System.currentTimeMillis();

        // A retry budget is per-day: a bad day must not disable retries forever.
        if (st.lastAttemptAt > 0 && !today.equals(dateOf(st.lastAttemptAt, region))) {
            st.retryCount = 0;
        }
        if (Config.get(context).manualMode()) {
            Log.i("Updater", "manual mode active: automatic Bing refresh skipped");
            return new Outcome(CODE_ALREADY, true, L10n.get(context, R.string.updater_manual_skip));
        }
        final boolean idle = isDeviceIdle(context);
        if (idle) {
            Log.i("Updater", "device is currently in Doze/idle; will prefer a small image "
                    + "so the short allowed network window is enough");
        }

        if (!force && !regionChanged && today.equals(st.appliedDate)) {
            Log.i("Updater", "already applied today (" + st.appliedDate + "), nothing to do");
            st.lastResult = L10n.get(context, R.string.updater_already_latest, st.appliedDate);
            st.save(dir);
            Alarms.cancelRetry(context);
            Alarms.cancelNightBackups(context);
            return new Outcome(CODE_ALREADY, true, L10n.get(context, R.string.updater_already_today, st.appliedDate));
        }

        // Force re-apply ("update now" in the App / action button / CLI) while
        // today's image is already applied and the quality mode did not change:
        // re-use the cached image instead of downloading again. This works
        // offline and avoids pointless network hiccups.
        if (force && !regionChanged && today.equals(st.appliedDate)) {
            File cached = new File(dir, "latest.jpg");
            if (cached.isFile() && cached.length() > MIN_IMAGE_BYTES
                    && cfg.mode().equals(st.imageMode)
                    && !cfg.manualMode()) {
                int[] cachedDim = null;
                try {
                    cachedDim = Jpeg.dimensions(cached);
                } catch (IOException ignored) {
                }
                if (cachedDim != null && cachedMatchesState(cached, st)) {
                    try {
                        WallpaperSetter.Outcome wm = WallpaperSetter.set(context, cached, cfg.dailyTarget());
                        st.appliedAt = now;
                        st.lastAttemptAt = now;
                        st.lastError = "";
                        st.retryCount = 0;
                        st.lastResult = L10n.get(context, R.string.updater_reapplied_cached);
                        st.region = region;
                        st.save(dir);
                        Config.get(context).setLastResult(st.lastResult);
                        Alarms.scheduleAll(context);
                        Log.i("Updater", "re-applied cached latest.jpg: " + wm.describe());
                        return new Outcome(CODE_APPLIED, true, st.lastResult);
                    } catch (Throwable t) {
                        Log.w("Updater", "re-applying cached image failed, will re-download: " + t);
                    }
                }
            }
        }

        Bing.Info info;
        try {
            info = Bing.fetchAny(market, deadline);
        } catch (IOException e) {
            Log.e("Updater", "fetching Bing metadata failed", e);
            return failLocked(context, dir, L10n.get(context, R.string.updater_fetch_meta_failed, e.getMessage()));
        }
        Log.i("Updater", "Bing image urlbase=" + info.urlbase + " startdate=" + info.startdate
                + " host=" + info.host + " title=" + info.title);
        String imageDate = Bing.localDate(info, region);
        if (imageDate.length() == 0 || !today.equals(imageDate)) {
            Log.w("Updater", "Bing image local date is " + imageDate + ", expected " + today
                    + "; will retry");
            return retryLocked(context, dir, st, now,
                    L10n.get(context, R.string.updater_bing_not_updated));
        }
        if (System.currentTimeMillis() > deadline - 8000L) {
            Log.w("Updater", "not enough time budget left after metadata fetch");
            return failLocked(context, dir, L10n.get(context, R.string.updater_time_budget));
        }

        String mode = cfg.mode();
        int[] target = targetSize(context);
        String portraitUrl = Bing.portrait1080Url(info.host, info);
        String uhdUrl = Bing.uhdUrl(info.host, info);
        String cropUrl = Bing.screenCropUrl(info.host, info, target[0], target[1]);
        String cropKind = "crop" + target[0] + "x" + target[1];
        String[] urls;
        String[] kinds;
        if (Config.MODE_ORIGINAL.equals(mode)) {
            if (idle) {
                // In Doze the network window is very short: small file first.
                urls = new String[]{portraitUrl, cropUrl, uhdUrl};
                kinds = new String[]{"portrait1080", cropKind, "uhd"};
            } else {
                urls = new String[]{uhdUrl, portraitUrl};
                kinds = new String[]{"uhd", "portrait1080"};
            }
        } else if (Config.MODE_PORTRAIT.equals(mode)) {
            urls = new String[]{portraitUrl,
                    Bing.screenCropUrl(info.host, info, 1080, 1920),
                    uhdUrl};
            kinds = new String[]{"portrait1080", "crop1080x1920", "uhd"};
        } else { // MODE_SCREEN (default)
            if (idle) {
                urls = new String[]{portraitUrl, cropUrl, uhdUrl};
                kinds = new String[]{"portrait1080", cropKind, "uhd"};
            } else {
                urls = new String[]{cropUrl, portraitUrl, uhdUrl};
                kinds = new String[]{cropKind, "portrait1080", "uhd"};
            }
        }

        File tmp = new File(dir, "download.jpg");
        IOException lastError = null;
        for (int i = 0; i < urls.length; i++) {
            if (System.currentTimeMillis() > deadline - 8000L) {
                lastError = new IOException(L10n.get(context, R.string.updater_budget_exceeded));
                Log.w("Updater", "deadline exceeded before candidate " + kinds[i]);
                break;
            }
            String url = urls[i];
            try {
                Log.i("Updater", "try[" + i + "] " + kinds[i] + " " + url);
                long bytes = downloadWithRetry(url, tmp, deadline);
                if (bytes < MIN_IMAGE_BYTES) {
                    throw new IOException(L10n.get(context, R.string.updater_image_too_small, bytes));
                }
                int[] dim = Jpeg.dimensions(tmp);
                if (dim == null) {
                    throw new IOException(L10n.get(context, R.string.error_invalid_jpeg));
                }
                if (!acceptDimensions(dim, kinds[i])) {
                    throw new IOException(L10n.get(context, R.string.updater_dimensions_unexpected, dim[0], dim[1]));
                }
                if (!Jpeg.hasEndMarker(tmp)) {
                    throw new IOException(L10n.get(context, R.string.updater_jpeg_incomplete));
                }
                if (System.currentTimeMillis() > deadline - 10000L) {
                    throw new IOException(L10n.get(context, R.string.updater_time_budget_set));
                }
                String sha = Digest.sha256(tmp);
                Log.i("Updater", "downloaded " + bytes + " bytes " + dim[0] + "x" + dim[1]
                        + " sha256=" + sha);

                if (!force && !regionChanged && sha.equals(st.sha256)
                        && !today.equals(st.appliedDate)) {
                    // Same bytes as yesterday => Bing has not switched the image
                    // yet (CDN lag). Do not mark today as done; retry a bit later.
                    Log.w("Updater", "image not updated server-side yet (same sha256), will retry");
                    return retryLocked(context, dir, st, now,
                            L10n.get(context, R.string.updater_bing_not_updated));
                }

                String how;
                try {
                    WallpaperSetter.Outcome wm = WallpaperSetter.set(context, tmp, cfg.dailyTarget());
                    how = wm.describe();
                } catch (Throwable t) {
                    Log.e("Updater", "setting wallpaper failed", t);
                    throw new IOException(L10n.get(context, R.string.updater_set_wallpaper_failed,
                            t.getClass().getSimpleName(), t.getMessage()));
                }

                String imageUrl = url;
                String sha256 = sha;
                int width = dim[0];
                int height = dim[1];
                long bytes2 = bytes;

                persistLatest(context, dir, tmp);
                st.appliedDate = today;
                st.appliedAt = now;
                st.startdate = imageDate;
                st.host = info.host;
                st.urlbase = info.urlbase;
                st.imageUrl = imageUrl;
                st.sha256 = sha256;
                st.bytes = bytes2;
                st.width = width;
                st.height = height;
                st.imageMode = mode;
                st.copyright = info.copyright == null ? "" : info.copyright;
                st.lastAttemptAt = now;
                st.retryCount = 0;
                st.lastError = "";
                st.manual = Config.get(context).manualMode() ? 1 : 0;
                st.lastResult = L10n.get(context, R.string.updater_success, today, width, height);
                st.region = region;
                st.save(dir);

                Config.get(context).setLastResult(st.lastResult);
                Alarms.cancelRetry(context);
                Alarms.cancelNightBackups(context);
                Alarms.scheduleAll(context);
                Log.i("Updater", "SUCCESS " + st.lastResult + " | " + how);
                return new Outcome(CODE_APPLIED, true, st.lastResult);
            } catch (IOException e) {
                lastError = e;
                Log.w("Updater", "candidate " + kinds[i] + " failed: " + e.getMessage());
            }
        }

        String msg = lastError == null ? L10n.get(context, R.string.updater_no_url) : lastError.getMessage();
        return failLocked(context, dir, msg);
    }

    private static void persistLatest(Context context, File dir, File tmp) {
        File latest = new File(dir, "latest.jpg");
        File latestTmp = new File(dir, "latest.jpg.tmp."
                + Thread.currentThread().getId() + "." + System.nanoTime());
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(tmp);
            out = new FileOutputStream(latestTmp);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
            try {
                out.getFD().sync();
            } catch (Exception syncIgnored) {
                // best effort
            }
        } catch (IOException e) {
            Log.w("Updater", "saving latest.jpg failed: " + e.getMessage());
            return;
        } finally {
            Digest.close(in);
            Digest.close(out);
        }
        if (!latestTmp.renameTo(latest)) {
            //noinspection ResultOfMethodCallIgnored
            latest.delete();
            //noinspection ResultOfMethodCallIgnored
            latestTmp.renameTo(latest);
        }
    }

    private static Outcome retryLocked(Context context, File dir, State st, long now, String message) {
        if (Config.get(context).manualMode()) {
            st.lastResult = L10n.get(context, R.string.updater_retry_manual_suffix, message);
            st.lastAttemptAt = now;
            st.save(dir);
            Config.get(context).setLastResult(st.lastResult);
            Log.w("Updater", "manual mode: no auto retry: " + message);
            return new Outcome(CODE_ERROR, false, st.lastResult);
        }
        int retry = st.retryCount + 1;
        st.retryCount = retry;
        st.lastAttemptAt = now;
        st.lastError = "";
        st.lastResult = L10n.get(context, R.string.updater_retry_scheduled_suffix, message, retry);
        st.save(dir);
        Config.get(context).setLastResult(st.lastResult);
        Alarms.scheduleRetry(context, retry);
        Log.w("Updater", "RETRY " + retry + " " + message + " (will keep retrying until success)");
        return new Outcome(CODE_RETRY, false, st.lastResult);
    }

    private static Outcome failLocked(Context context, File dir, String message) {
        State st = State.load(dir);
        st.lastAttemptAt = System.currentTimeMillis();
        st.lastError = message == null ? L10n.get(context, R.string.error_unknown) : message;

        // If today's wallpaper is already in place (typical when the user taps
        // "update now" again and the network hiccups), don't alarm the user:
        // the existing wallpaper is fine.
        String today = today(context);
        if (today.equals(st.appliedDate)) {
            st.retryCount = 0;
            st.lastResult = L10n.get(context, R.string.updater_refresh_failed_ok,
                    st.lastError, st.appliedDate);
            st.save(dir);
            Config.get(context).setLastResult(st.lastResult);
            Alarms.cancelRetry(context);
            Alarms.cancelNightBackups(context);
            Log.w("Updater", "FAILED but today's wallpaper is already applied: " + st.lastError);
            return new Outcome(CODE_ALREADY, true, st.lastResult);
        }

        // Manual mode: never schedule hidden automatic Bing downloads.
        if (Config.get(context).manualMode()) {
            st.lastResult = L10n.get(context, R.string.updater_failed_manual, st.lastError);
            st.save(dir);
            Config.get(context).setLastResult(st.lastResult);
            Log.w("Updater", "manual mode: fail without auto retry: " + st.lastError);
            return new Outcome(CODE_ERROR, false, st.lastResult);
        }
        // Not applied yet: keep retrying forever until it succeeds.
        int retry = st.retryCount + 1;
        st.retryCount = retry;
        st.lastResult = L10n.get(context, R.string.updater_failed_retry, st.lastError, retry);
        st.save(dir);
        Config.get(context).setLastResult(st.lastResult);
        Alarms.scheduleRetry(context, retry);
        Log.w("Updater", "FAILED (" + st.lastError + "), retry #" + retry
                + " scheduled (will keep retrying until success)");
        return new Outcome(CODE_RETRY, false, st.lastResult);
    }

    /** Make sure latest.jpg really is the image recorded in state before reuse. */
    private static boolean cachedMatchesState(File cached, State st) {
        if (st.sha256 == null || st.sha256.length() == 0) {
            return false;
        }
        try {
            return st.sha256.equals(Digest.sha256(cached));
        } catch (IOException e) {
            return false;
        }
    }

    /** True while the device is in Doze / deep idle (short network window). */
    private static boolean isDeviceIdle(Context context) {
        try {
            if (Build.VERSION.SDK_INT < 23) {
                return false;
            }
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isDeviceIdleMode();
        } catch (Throwable t) {
            return false;
        }
    }

    private static long downloadWithRetry(String url, File dest, long deadline) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return Http.download(url, dest, MAX_IMAGE_BYTES, deadline);
            } catch (IOException e) {
                last = e;
                long left = deadline - System.currentTimeMillis();
                Log.w("Updater", "download attempt " + (attempt + 1) + " failed: "
                        + e.getMessage() + " (budget left " + Math.max(0, left / 1000) + "s)");
                if (attempt == 0 && left > 15000) {
                    try {
                        Thread.sleep(1500);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                } else {
                    break;
                }
            }
        }
        throw last != null ? last : new IOException("download failed");
    }

    static int[] targetSize(Context context) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        if (w <= 0 || h <= 0) {
            w = 1080;
            h = 2400;
        }
        if (w > h) {
            int t = w;
            w = h;
            h = t;
        }
        // Keep requests sane on high-res devices.
        if (h > 3840) {
            float scale = 3840f / h;
            w = Math.max(1, Math.round(w * scale));
            h = 3840;
        }
        if (w < 480) {
            w = 480;
        }
        if (h < 800) {
            h = 800;
        }
        return new int[]{w, h};
    }

    /**
     * Candidate-specific sanity checks. A "screen crop" is expected to be a
     * portrait phone-sized image; the fallbacks (Bing's portrait variant, the
     * untouched UHD) are accepted too so a failed crop request does not kill
     * the whole update.
     */
    private static boolean acceptDimensions(int[] dim, String kind) {
        int w = dim[0];
        int h = dim[1];
        if (w < 480 || h < 800) {
            return false; // placeholder / error image
        }
        if (kind != null && kind.startsWith("crop")) {
            return h > w && h >= 800;
        }
        if ("portrait1080".equals(kind)) {
            return h > w && w >= 900 && h >= 1600;
        }
        if ("uhd".equals(kind)) {
            return w >= 1920 && h >= 1080;
        }
        return false;
    }
}
