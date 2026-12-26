package com.bingwall;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manual wallpaper mode:
 *  - one selected wallpaper  -> stays forever;
 *  - several selected ones   -> a random one is applied every N minutes using
 *    the same highest-level alarm-clock alarm used by the daily refresh.
 *
 * 1.2.4 adds independent home/lock channels (a "both" selection keeps them
 * paired and synchronized) and lets cached wallpapers that are no longer in
 * Bing's history stay visible/usable offline.
 *
 * The selected wallpapers are cached as full JPEGs, so rotation works offline
 * after the first download.
 */
public final class ManualWallpaper {

    public static final int MIN_INTERVAL_MINUTES = 1;
    public static final int MAX_INTERVAL_MINUTES = 1440;

    private static final long MIN_BYTES = 40L * 1024;
    private static final long MAX_BYTES = 24L * 1024 * 1024;
    private static final Random RND = new Random();

    /** Every manual-cache entry keeps all three Bing variants. */
    public static final String[] CACHE_MODES = {
            Config.MODE_SCREEN, Config.MODE_ORIGINAL, Config.MODE_PORTRAIT
    };
    private static final ReentrantLock CACHE_ALL_LOCK = new ReentrantLock();

    private ManualWallpaper() {
    }

    /** Result of trying to fill all three quality variants for a set of entries. */
    public static final class CacheResult {
        public final int requested;
        public final int skipped;
        public final int complete;
        public final int partial;
        public final int failed;
        public final int filesReady;
        public final int filesFailed;

        CacheResult(int requested, int skipped, int complete, int partial, int failed,
                    int filesReady, int filesFailed) {
            this.requested = requested;
            this.skipped = skipped;
            this.complete = complete;
            this.partial = partial;
            this.failed = failed;
            this.filesReady = filesReady;
            this.filesFailed = filesFailed;
        }

        public boolean anySuccess() {
            return complete + partial > 0;
        }
    }

    /** Enable manual mode and arm/clear the alarm chain accordingly. */
    public static void enterManualMode(Context context) {
        Config.get(context).setManualMode(true);
        State st = State.load(context.getFilesDir());
        st.manual = 1;
        st.save(context.getFilesDir());
        Alarms.scheduleAll(context);
        Log.i("ManualWallpaper", "manual mode ON, home=" + ManualStore.count(context)
                + " lock=" + ManualStore.countLock(context));
    }

    /** Disable manual mode and go back to the daily automatic refresh. */
    public static void exitManualMode(final Context context) {
        Config cfg = Config.get(context);
        cfg.setManualMode(false);
        cfg.setManualPair(false);
        cfg.setManualLastAtFor(Config.TARGET_BOTH, 0L);
        cfg.setManualLastFor(Config.TARGET_BOTH, "");
        ManualStore.save(context, new ArrayList<ManualEntry>());
        ManualStore.saveLock(context, new ArrayList<ManualEntry>());
        State st = State.load(context.getFilesDir());
        st.manual = 0;
        // Force the auto refresh to download today's Bing image instead of
        // re-applying the cached manual wallpaper.
        st.appliedDate = "";
        st.save(context.getFilesDir());
        Alarms.scheduleAll(context);
        CatchUpJobService.schedule(context);
        Log.i("ManualWallpaper", "manual mode OFF, back to daily auto refresh");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Updater.run(context, "manual-exit", true, 90_000L);
                } catch (Throwable t) {
                    Log.w("ManualWallpaper", "auto refresh after exit failed: " + t);
                }
            }
        }, "bingwall-manual-exit").start();
    }

    /** Home-screen selection (legacy accessor). */
    public static List<ManualEntry> entries(Context context) {
        return ManualStore.load(context);
    }

    public static List<ManualEntry> entries(Context context, int target) {
        return ManualStore.loadForTarget(context, target);
    }

    /**
     * Save the chosen set, enable manual mode and (re)arm the chain.
     * Legacy overload: the old shared selection applied to both screens.
     */
    public static void saveSelection(Context context, List<ManualEntry> list) {
        saveSelection(context, list, Config.TARGET_BOTH);
    }

    public static void saveSelection(Context context, List<ManualEntry> list, int target) {
        List<ManualEntry> copy = new ArrayList<>();
        if (list != null) {
            copy.addAll(list);
        }
        ManualStore.saveForTarget(context, copy, target);
        Config cfg = Config.get(context);
        cfg.setManualMode(true);
        cfg.setManualPair(target == Config.TARGET_BOTH);
        cfg.setManualLastAtFor(target, System.currentTimeMillis());
        State st = State.load(context.getFilesDir());
        st.manual = 1;
        st.save(context.getFilesDir());
        Alarms.scheduleAll(context);
        preCacheAllAsync(context, copy);
    }

    /** Apply one history wallpaper to both screens (legacy). */
    public static void applyEntry(Context context, ManualEntry entry, long deadline) throws IOException {
        applyEntry(context, entry, deadline, Config.TARGET_BOTH);
    }

    /** Apply one wallpaper (from Bing or the local cache) to the requested target. */
    public static void applyEntry(Context context, ManualEntry entry, long deadline, int target)
            throws IOException {
        if (entry == null || entry.startdate == null || entry.startdate.length() == 0) {
            throw new IOException(L10n.get(context, R.string.manual_invalid_entry));
        }
        if (target != Config.TARGET_HOME && target != Config.TARGET_LOCK) {
            target = Config.TARGET_BOTH;
        }
        String mode = Config.get(context).mode();
        String url = urlForMode(context, entry, mode);

        File file = null;
        IOException downloadError = null;
        File modeFile = cacheFile(context, entry, mode);
        if (isValidCacheFile(modeFile)) {
            file = modeFile;
        } else if (url != null) {
            try {
                file = ensureCached(context, entry, mode, url, deadline);
            } catch (IOException e) {
                downloadError = e;
            }
        }
        if (file == null || !isValidCacheFile(file)) {
            File fallback = findAnyValidCachedFile(context, entry.startdate);
            if (fallback != null) {
                file = fallback;
            }
        }
        if (file == null) {
            if (downloadError != null) {
                throw downloadError;
            }
            throw new IOException(L10n.get(context, R.string.manual_cache_deleted));
        }

        int[] dim = Jpeg.dimensions(file);
        if (dim == null || !Jpeg.hasEndMarker(file)) {
            // Cache is corrupt: delete and retry the normal download once when
            // this entry still carries Bing metadata.
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            if (url != null) {
                file = ensureCached(context, entry, mode, url, deadline);
                dim = Jpeg.dimensions(file);
            }
            if (dim == null) {
                throw new IOException(L10n.get(context, R.string.error_invalid_jpeg));
            }
        }
        saveCachedMeta(context, entry);

        WallpaperSetter.Outcome outcome = WallpaperSetter.set(context, file, target);

        State st = State.load(context.getFilesDir());
        st.appliedDate = Updater.today(context);
        st.appliedAt = System.currentTimeMillis();
        st.region = Config.get(context).regionOrChina();
        st.startdate = entry.startdate;
        st.host = entry.host == null ? "" : entry.host;
        st.urlbase = entry.urlbase == null ? "" : entry.urlbase;
        st.imageUrl = url == null ? "" : url;
        st.sha256 = Digest.sha256(file);
        st.bytes = file.length();
        st.width = dim[0];
        st.height = dim[1];
        st.imageMode = mode;
        st.copyright = entry.copyrightFor(Config.get(context).regionOrChina());
        st.lastAttemptAt = st.appliedAt;
        st.retryCount = 0;
        st.lastError = "";
        st.manual = 1;
        st.lastResult = L10n.get(context, R.string.manual_applied_result, entry.dateText());
        st.save(context.getFilesDir());

        Config cfg = Config.get(context);
        cfg.setLastResult(st.lastResult);
        cfg.setManualLastFor(target, entry.startdate);
        copyToLatest(context, file);
        Log.i("ManualWallpaper", "applied " + entry.dateText() + " target="
                + Config.targetLabel(context, target) + " | " + outcome.describe());
    }

    /** Pick a random selected wallpaper for both screens (legacy). */
    public static boolean rotate(Context context) {
        return rotate(context, Config.TARGET_BOTH);
    }

    /** Pick a random selected wallpaper for the requested target. */
    public static boolean rotate(Context context, int target) {
        if (target != Config.TARGET_HOME && target != Config.TARGET_LOCK) {
            target = Config.TARGET_BOTH;
        }
        Config cfg = Config.get(context);
        if (!cfg.manualMode()) {
            Alarms.cancelManualRotationTarget(context, target);
            Log.i("ManualWallpaper", "rotate ignored: manual mode is off");
            return false;
        }
        List<ManualEntry> list = target == Config.TARGET_LOCK
                ? ManualStore.loadLock(context) : ManualStore.load(context);
        if (list.size() < 2) {
            Alarms.cancelManualRotationTarget(context, target);
            return false;
        }
        String last = cfg.manualLastFor(target);
        long deadline = System.currentTimeMillis() + 25_000L;
        int n = list.size();
        int start = RND.nextInt(n);
        boolean ok = false;
        for (int i = 0; i < n; i++) {
            ManualEntry e = list.get((start + i) % n);
            if (e.startdate.equals(last)) {
                continue;
            }
            try {
                applyEntry(context, e, deadline, target);
                ok = true;
                break;
            } catch (Throwable t) {
                Log.w("ManualWallpaper", "rotate failed for " + e.startdate + ": " + t);
            }
            if (System.currentTimeMillis() > deadline) {
                break;
            }
        }
        // Anchor the next rotation to this attempt so repeated scheduleAll()
        // calls (JobScheduler / daemon) do not shift the cadence.
        cfg.setManualLastAtFor(target, System.currentTimeMillis());
        // Failed rounds retry in 5 minutes instead of waiting a whole interval.
        if (ok) {
            Alarms.scheduleManualRotation(context);
        } else {
            Alarms.scheduleManualRotationRetry(context, target);
        }
        Log.i("ManualWallpaper", "rotate target=" + Config.targetLabel(context, target)
                + " " + (ok ? "ok" : "failed"));
        return ok;
    }

    /**
     * Download every quality variant of the chosen wallpapers in the background.
     * Manual caching is always all-or-nothing per quality: the current display
     * mode is never used to limit what gets cached.
     */
    public static void preCacheAllAsync(final Context context, final List<ManualEntry> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (!Config.get(context).manualMode()) {
                    return;
                }
                List<ManualEntry> subset = new ArrayList<>();
                for (ManualEntry e : list) {
                    if (e.hasRemote()) {
                        subset.add(e);
                    }
                }
                if (subset.isEmpty()) {
                    return;
                }
                CacheResult r = cacheAllQualities(context, subset,
                        System.currentTimeMillis() + 10 * 60 * 1000L);
                Log.i("ManualWallpaper", "pre-cache all qualities: complete=" + r.complete
                        + " partial=" + r.partial + " failed=" + r.failed);
            }
        }, "bingwall-precache").start();
    }

    /**
     * Cache screen, original and portrait variants for the given entries.
     * Blocking; run from a worker thread. Existing valid files are reused.
     */
    public static CacheResult cacheAllQualities(Context context, List<ManualEntry> list,
                                                long deadline) {
        return cacheAllQualities(context, list, deadline, true);
    }

    /** Non-blocking variant used by the manual "cache all qualities" button. */
    public static CacheResult tryCacheAllQualities(Context context, List<ManualEntry> list,
                                                   long deadline) {
        return cacheAllQualities(context, list, deadline, false);
    }

    private static CacheResult cacheAllQualities(Context context, List<ManualEntry> list,
                                                 long deadline, boolean wait) {
        if (list == null || list.isEmpty()) {
            return new CacheResult(0, 0, 0, 0, 0, 0, 0);
        }
        boolean locked = false;
        try {
            if (wait) {
                CACHE_ALL_LOCK.lock();
                locked = true;
            } else {
                locked = CACHE_ALL_LOCK.tryLock(1500L, TimeUnit.MILLISECONDS);
                if (!locked) {
                    return null;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        try {
            int skipped = 0;
            int complete = 0;
            int partial = 0;
            int failed = 0;
            int filesReady = 0;
            int filesFailed = 0;
            for (ManualEntry e : list) {
                if (System.currentTimeMillis() > deadline) {
                    failed++;
                    continue;
                }
                if (e == null || !e.hasRemote()) {
                    skipped++;
                    continue;
                }
                int ok = 0;
                for (String mode : CACHE_MODES) {
                    if (System.currentTimeMillis() > deadline) {
                        break;
                    }
                    try {
                        String url = urlForMode(context, e, mode);
                        if (url == null) {
                            continue;
                        }
                        ensureCached(context, e, mode, url, deadline);
                        ok++;
                        filesReady++;
                    } catch (Throwable t) {
                        filesFailed++;
                        Log.w("ManualWallpaper", "cache-all " + mode + " failed for "
                                + e.startdate + ": " + t);
                    }
                }
                if (ok == CACHE_MODES.length) {
                    complete++;
                } else if (ok > 0) {
                    partial++;
                } else {
                    failed++;
                }
            }
            return new CacheResult(list.size(), skipped, complete, partial, failed,
                    filesReady, filesFailed);
        } finally {
            if (locked) {
                CACHE_ALL_LOCK.unlock();
            }
        }
    }

    /** Fetch Bing's currently downloadable history and fill all three qualities. */
    public static CacheResult cacheBingHistoryAllQualities(Context context, long deadline)
            throws IOException {
        String region = Config.get(context).regionOrChina();
        List<Bing.Info> history = Bing.fetchHistory(Config.marketForRegion(region), deadline);
        List<ManualEntry> entries = new ArrayList<>();
        for (Bing.Info i : history) {
            if (i == null || i.startdate == null || i.startdate.length() == 0) {
                continue;
            }
            entries.add(ManualEntry.fromBing(i, region));
        }
        return cacheAllQualities(context, entries, deadline);
    }

    /**
     * Cache today's image for the selected market. Returns a complete result only
     * when all three quality variants were written. Used by the daily
     * auto-cache job; does not change the applied wallpaper.
     */
    public static CacheResult cacheDailyForRegion(Context context, String region, long deadline)
            throws IOException {
        String market = Config.marketForRegion(region);
        Bing.Info info = Bing.fetchAny(market, deadline);
        if (info == null || info.startdate == null || info.startdate.length() == 0) {
            throw new IOException("no current Bing image");
        }
        String localDate = Bing.localDate(info, region);
        if (!Config.todayForRegion(region).equals(localDate)) {
            throw new IOException("Bing image for this market day is not available yet");
        }
        ManualEntry entry = ManualEntry.fromBing(info, region);
        List<ManualEntry> one = new ArrayList<>();
        one.add(entry);
        return cacheAllQualities(context, one, deadline);
    }

    /**
     * Daily auto-update hook: after today's Bing image was applied, fill all
     * three qualities into the manual cache library when automatic caching is on.
     * Runs in the background and leaves latest.jpg untouched.
     */
    public static void cacheDailyAfterUpdate(final Context context, final ManualEntry entry) {
        if (entry == null || !entry.hasRemote()
                || entry.startdate == null || entry.startdate.length() == 0
                || !Config.get(context).autoCacheEnabled()) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<ManualEntry> one = new ArrayList<>();
                one.add(entry);
                CacheResult r = cacheAllQualities(context, one,
                        System.currentTimeMillis() + 5 * 60 * 1000L);
                Log.i("ManualWallpaper", "daily all-quality cache " + entry.startdate
                        + ": complete=" + r.complete + " partial=" + r.partial
                        + " failed=" + r.failed);
            }
        }, "bingwall-daily-cache").start();
    }

    private static String urlForMode(Context context, ManualEntry entry, String mode) {
        if (entry == null || !entry.hasRemote()) {
            return null;
        }
        Bing.Info info = new Bing.Info();
        info.host = entry.host;
        info.urlbase = entry.urlbase;
        info.startdate = entry.startdate;
        info.title = entry.title;
        info.copyright = entry.copyright;
        if (Config.MODE_ORIGINAL.equals(mode)) {
            return Bing.uhdUrl(entry.host, info);
        }
        if (Config.MODE_PORTRAIT.equals(mode)) {
            return Bing.portrait1080Url(entry.host, info);
        }
        int[] target = Updater.targetSize(context);
        return Bing.screenCropUrl(entry.host, info, target[0], target[1]);
    }

    // ------------------------------------------------------------------ cache access

    private static File cacheDir(Context context) {
        File dir = new File(context.getFilesDir(), "manualcache");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    private static File thumbsDir(Context context) {
        File dir = new File(context.getFilesDir(), "thumbs");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    private static File cacheFile(Context context, ManualEntry entry, String mode) {
        String name = safeDate(entry.startdate);
        String m = mode == null ? "screen" : mode.replaceAll("[^0-9A-Za-z_-]", "_");
        return new File(cacheDir(context), "manual_" + name + "_" + m + ".jpg");
    }

    private static String safeDate(String startdate) {
        String name = startdate == null ? "" : startdate.replaceAll("[^0-9A-Za-z_-]", "_");
        return name.length() == 0 ? "img" : name;
    }

    private static boolean isValidCacheFile(File f) {
        if (f == null || !f.isFile() || f.length() < MIN_BYTES) {
            return false;
        }
        try {
            return Jpeg.dimensions(f) != null && Jpeg.hasEndMarker(f);
        } catch (Throwable t) {
            return false;
        }
    }

    private static File ensureCached(Context context, ManualEntry entry, String mode, String url,
                                     long deadline) throws IOException {
        File f = cacheFile(context, entry, mode);
        if (f.isFile() && f.length() >= MIN_BYTES) {
            int[] dim = Jpeg.dimensions(f);
            if (dim != null && Jpeg.hasEndMarker(f)) {
                saveCachedMeta(context, entry);
                return f;
            }
        }
        Http.download(url, f, MAX_BYTES, deadline);
        saveCachedMeta(context, entry);
        return f;
    }

    /** Persist the display metadata next to the JPEG cache (keeps old names visible). */
    private static void saveCachedMeta(Context context, ManualEntry entry) {
        if (entry == null || entry.startdate == null || entry.startdate.length() == 0) {
            return;
        }
        if ((entry.title == null || entry.title.length() == 0)
                && (entry.host == null || entry.host.length() == 0)
                && (entry.urlbase == null || entry.urlbase.length() == 0)
                && (entry.copyright == null || entry.copyright.length() == 0)
                && (entry.titleEn == null || entry.titleEn.length() == 0)
                && (entry.copyrightEn == null || entry.copyrightEn.length() == 0)) {
            return;
        }
        ManualStore.saveMeta(context, entry);
    }

    /**
     * Title/copyright backfill for the selected market: whenever Bing still
     * publishes an image, copy its regional title and local date onto all cached
     * and selected entries that carry the same image identity. Older images that
     * Bing no longer publishes keep the other language's title/placeholder.
     */
    public static void refreshCachedTitles(Context context, String region,
                                           List<ManualEntry> remote) {
        if (remote == null || remote.isEmpty()) {
            return;
        }
        Map<String, ManualEntry> byImage = new HashMap<>();
        for (ManualEntry e : remote) {
            if (e == null) {
                continue;
            }
            String key = Bing.imageKey(e.urlbase);
            if (key.length() > 0 && !byImage.containsKey(key)) {
                byImage.put(key, e);
            }
        }
        if (byImage.isEmpty()) {
            return;
        }
        Map<String, ManualEntry> meta = ManualStore.loadMeta(context);
        List<ManualEntry> updatedMeta = new ArrayList<>();
        for (ManualEntry e : meta.values()) {
            if (applyRemoteMeta(context, e, region, byImage)) {
                updatedMeta.add(e);
            }
        }
        if (!updatedMeta.isEmpty()) {
            ManualStore.saveMetaAll(context, updatedMeta);
        }
        for (int target = 0; target < 2; target++) {
            List<ManualEntry> saved = target == 0
                    ? ManualStore.load(context) : ManualStore.loadLock(context);
            boolean changed = false;
            for (ManualEntry e : saved) {
                if (applyRemoteMeta(context, e, region, byImage)) {
                    changed = true;
                }
            }
            if (changed) {
                if (target == 0) {
                    ManualStore.save(context, saved);
                } else {
                    ManualStore.saveLock(context, saved);
                }
            }
        }
    }

    private static boolean applyRemoteMeta(Context context, ManualEntry entry, String region,
                                           Map<String, ManualEntry> byImage) {
        if (entry == null) {
            return false;
        }
        ManualEntry remote = byImage.get(Bing.imageKey(entry.urlbase));
        if (remote == null) {
            return false;
        }
        String title = remote.titleFor(region);
        if (title == null || title.length() == 0 || ManualEntry.PLACEHOLDER_TITLE.equals(title)) {
            return false;
        }
        boolean changed = false;
        if (!title.equals(entry.titleFor(region))) {
            entry.setTitleFor(region, title);
            changed = true;
        }
        String copyright = remote.copyrightFor(region);
        if (copyright != null && copyright.length() > 0
                && !copyright.equals(entry.copyrightFor(region))) {
            entry.setCopyrightFor(region, copyright);
            changed = true;
        }
        if (remote.marketDate != null && remote.marketDate.length() == 10
                && !remote.marketDate.equals(entry.marketDate)) {
            entry.marketDate = remote.marketDate;
            changed = true;
        }
        return changed;
    }

    /** Total cached bytes per wallpaper date (all quality variants). */
    public static Map<String, Long> cacheSizes(Context context) {
        Map<String, Long> out = new HashMap<>();
        File[] files = cacheDir(context).listFiles();
        if (files == null) {
            return out;
        }
        for (File f : files) {
            String date = dateOfCacheFile(f.getName());
            if (date == null) {
                continue;
            }
            Long old = out.get(date);
            out.put(date, (old == null ? 0L : old) + f.length());
        }
        return out;
    }

    private static String dateOfCacheFile(String name) {
        if (name == null || !name.startsWith("manual_") || !name.endsWith(".jpg")) {
            return null;
        }
        int end = name.indexOf('_', 7);
        if (end <= 7) {
            return null;
        }
        return name.substring(7, end);
    }

    /** A valid full-size cached JPEG for this date (current quality preferred by caller). */
    public static File findAnyCachedFile(Context context, String startdate) {
        return findCached(context, startdate, true);
    }

    private static File findAnyValidCachedFile(Context context, String startdate) {
        return findCached(context, startdate, true);
    }

    private static File findCached(Context context, String startdate, boolean validate) {
        String date = safeDate(startdate);
        File[] files = cacheDir(context).listFiles();
        if (files == null) {
            return null;
        }
        File best = null;
        for (File f : files) {
            if (!date.equals(dateOfCacheFile(f.getName()))) {
                continue;
            }
            if (validate && !isValidCacheFile(f)) {
                continue;
            }
            if (best == null || f.length() > best.length()) {
                best = f;
            }
        }
        return best;
    }

    /** Cache used by the picker to render an old cached wallpaper without network. */
    public static File thumbSource(Context context, String startdate) {
        File thumb = new File(thumbsDir(context), safeDate(startdate) + ".jpg");
        if (thumb.isFile() && thumb.length() > 1024) {
            return thumb;
        }
        return findAnyCachedFile(context, startdate);
    }

    /**
     * Delete every cached quality variant and thumbnail for the given entries.
     * Entries are also removed from both manual selections. The currently
     * applied wallpaper (latest.jpg) is deliberately kept.
     *
     * @return number of wallpaper dates that had cache files removed
     */
    public static int deleteCached(Context context, List<ManualEntry> entries) {
        Set<String> dates = new HashSet<>();
        if (entries != null) {
            for (ManualEntry e : entries) {
                if (e != null && e.startdate != null && e.startdate.length() > 0) {
                    dates.add(e.startdate);
                }
            }
        }
        if (dates.isEmpty()) {
            return 0;
        }
        File cacheDir = cacheDir(context);
        File thumbsDir = thumbsDir(context);
        int removed = 0;
        for (String date : dates) {
            String prefix = "manual_" + safeDate(date) + "_";
            boolean any = false;
            File[] files = cacheDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    String name = f.getName();
                    if (name.startsWith(prefix) && (name.endsWith(".jpg") || name.endsWith(".jpg.part"))) {
                        if (f.delete()) {
                            any = true;
                        }
                    }
                }
            }
            File thumb = new File(thumbsDir, safeDate(date) + ".jpg");
            if (thumb.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                thumb.delete();
            }
            if (any) {
                removed++;
            }
        }
        ManualStore.removeDates(context, dates);
        ManualStore.removeMeta(context, dates);
        Config cfg = Config.get(context);
        if (dates.contains(cfg.manualLastFor(Config.TARGET_HOME))) {
            cfg.setManualLastFor(Config.TARGET_HOME, "");
        }
        if (dates.contains(cfg.manualLastFor(Config.TARGET_LOCK))) {
            cfg.setManualLastFor(Config.TARGET_LOCK, "");
        }
        Alarms.scheduleAll(context);
        Log.i("ManualWallpaper", "deleted cache for " + removed + " wallpaper(s)");
        return removed;
    }

    /** True when a yyyyMMdd date is strictly older than 15 calendar days. */
    public static boolean isOlderThan15Days(String startdate) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyyMMdd", Locale.US);
            fmt.setLenient(false);
            Date d = fmt.parse(startdate);
            Calendar limit = Calendar.getInstance();
            limit.add(Calendar.DAY_OF_YEAR, -15);
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            return c.getTimeInMillis() < limit.getTimeInMillis();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void copyToLatest(Context context, File src) {
        File latest = new File(context.getFilesDir(), "latest.jpg");
        File tmp = new File(context.getFilesDir(), "latest.jpg.tmp."
                + Thread.currentThread().getId() + "." + System.nanoTime());
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(tmp);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
            try {
                out.getFD().sync();
            } catch (Exception ignored) {
            }
        } catch (IOException e) {
            Log.w("ManualWallpaper", "saving latest.jpg failed: " + e);
            return;
        } finally {
            Digest.close(in);
            Digest.close(out);
        }
        if (!tmp.renameTo(latest)) {
            //noinspection ResultOfMethodCallIgnored
            latest.delete();
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(latest);
        }
    }
}
