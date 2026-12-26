package com.bingwall;

import android.content.Context;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;

/**
 * Persists the wallpapers chosen in the manual picker (private app files).
 *
 * 1.2.4 introduced independent home/lock channels. The old manual.txt stays the
 * home-screen list, and manual_lock.txt is the lock-screen list. On the first
 * run after upgrading, an existing manual.txt is copied to the lock channel and
 * the pair flag is set, which keeps the old "same selection on both screens"
 * behavior intact.
 */
public final class ManualStore {

    private static final String FILE_HOME = "manual.txt";
    private static final String FILE_LOCK = "manual_lock.txt";
    /** Cached metadata (title/url) for wallpapers whose image is in manualcache. */
    private static final String FILE_META = "manualmeta.txt";

    private ManualStore() {
    }

    private static File homeFile(Context context) {
        return new File(context.getFilesDir(), FILE_HOME);
    }

    private static File lockFile(Context context) {
        return new File(context.getFilesDir(), FILE_LOCK);
    }

    private static File metaFile(Context context) {
        return new File(context.getFilesDir(), FILE_META);
    }

    /** Home-screen selection (legacy manual.txt). */
    public static List<ManualEntry> load(Context context) {
        return read(homeFile(context));
    }

    public static List<ManualEntry> loadLock(Context context) {
        migrateLegacy(context);
        return read(lockFile(context));
    }

    public static List<ManualEntry> loadForTarget(Context context, int target) {
        if (target == Config.TARGET_LOCK) {
            return loadLock(context);
        }
        if (target == Config.TARGET_BOTH) {
            List<ManualEntry> merged = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            for (ManualEntry e : load(context)) {
                if (seen.add(e.startdate)) {
                    merged.add(e);
                }
            }
            for (ManualEntry e : loadLock(context)) {
                if (seen.add(e.startdate)) {
                    merged.add(e);
                }
            }
            return merged;
        }
        return load(context);
    }

    public static void save(Context context, List<ManualEntry> list) {
        write(homeFile(context), list);
    }

    public static void saveLock(Context context, List<ManualEntry> list) {
        migrateLegacy(context);
        write(lockFile(context), list);
    }

    public static void saveForTarget(Context context, List<ManualEntry> list, int target) {
        if (target == Config.TARGET_LOCK) {
            saveLock(context, list);
        } else if (target == Config.TARGET_BOTH) {
            save(context, list);
            saveLock(context, list);
        } else {
            save(context, list);
        }
    }

    public static int count(Context context) {
        return load(context).size();
    }

    public static int countLock(Context context) {
        return loadLock(context).size();
    }

    /** Number of distinct wallpaper dates selected on either screen. */
    public static int totalCount(Context context) {
        Set<String> dates = new LinkedHashSet<>();
        for (ManualEntry e : load(context)) {
            dates.add(e.startdate);
        }
        for (ManualEntry e : loadLock(context)) {
            dates.add(e.startdate);
        }
        return dates.size();
    }

    public static void removeDates(Context context, Collection<String> dates) {
        if (dates == null || dates.isEmpty()) {
            return;
        }
        Set<String> drop = new LinkedHashSet<>(dates);
        save(context, withoutDates(load(context), drop));
        saveLock(context, withoutDates(loadLock(context), drop));
    }

    /**
     * One-time 2.2.0 data migration. Before 2.2.0 the manual cache used Bing's
     * UTC startdate labels as keys; those are one day behind the Chinese market
     * date and can collide with a different British-market image. Move every
     * legacy key, cache file, thumbnail and current-state date to the market
     * local date, and mark the legacy entries with a marketDate.
     */
    public static void migrateLocalDates(Context context) {
        synchronized (ManualStore.class) {
            Config cfg = Config.get(context);
            if (cfg.manualLocalDatesMigrated()) {
                return;
            }
            try {
                boolean changed = false;
                List<ManualEntry> home = read(homeFile(context));
                if (shiftEntries(home)) {
                    write(homeFile(context), home);
                    changed = true;
                }
                List<ManualEntry> lock = read(lockFile(context));
                if (shiftEntries(lock)) {
                    write(lockFile(context), lock);
                    changed = true;
                }
                List<ManualEntry> meta = read(metaFile(context));
                if (shiftEntries(meta)) {
                    write(metaFile(context), meta);
                    changed = true;
                }

                State st = State.load(context.getFilesDir());
                String stateDate = shiftDate(st.startdate);
                if (stateDate.length() > 0) {
                    st.startdate = stateDate;
                    st.save(context.getFilesDir());
                    changed = true;
                }
                String homeLast = shiftDate(cfg.manualLastFor(Config.TARGET_HOME));
                if (homeLast.length() > 0) {
                    cfg.setManualLastFor(Config.TARGET_HOME, homeLast);
                    changed = true;
                }
                String lockLast = shiftDate(cfg.manualLastFor(Config.TARGET_LOCK));
                if (lockLast.length() > 0) {
                    cfg.setManualLastFor(Config.TARGET_LOCK, lockLast);
                    changed = true;
                }
                if (shiftCacheFiles(context)) {
                    changed = true;
                }
                if (changed) {
                    cfg.setManualLocalDatesMigrated(true);
                    Log.i("ManualStore", "migrated legacy date keys to market local dates");
                } else {
                    // No legacy data at all: record the migration so it is never
                    // applied to newly-created local-date rows later.
                    cfg.setManualLocalDatesMigrated(true);
                }
            } catch (Throwable t) {
                Log.w("ManualStore", "local-date migration failed: " + t);
            }
        }
    }

    private static boolean shiftEntries(List<ManualEntry> list) {
        boolean changed = false;
        for (ManualEntry e : list) {
            if (e == null || e.startdate == null || e.startdate.length() == 0) {
                continue;
            }
            if (e.marketDate != null && e.marketDate.length() == 10) {
                continue;
            }
            String shifted = shiftDate(e.startdate);
            if (shifted.length() == 0) {
                continue;
            }
            e.startdate = shifted;
            e.marketDate = shifted.substring(0, 4) + "-" + shifted.substring(4, 6)
                    + "-" + shifted.substring(6, 8);
            changed = true;
        }
        return changed;
    }

    private static String shiftDate(String yyyymmdd) {
        if (yyyymmdd == null || yyyymmdd.length() != 8) {
            return "";
        }
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date date = format.parse(yyyymmdd);
            Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            calendar.setTime(date);
            calendar.add(Calendar.DAY_OF_YEAR, 1);
            return format.format(calendar.getTime());
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean shiftCacheFiles(Context context) {
        TreeSet<String> dates = new TreeSet<>();
        File cacheDir = new File(context.getFilesDir(), "manualcache");
        File thumbsDir = new File(context.getFilesDir(), "thumbs");
        collectCacheDates(cacheDir, dates);
        collectThumbDates(thumbsDir, dates);
        boolean changed = false;
        // Descending order avoids overwriting date+1 before its files move to date+2.
        for (String oldDate : dates.descendingSet()) {
            String newDate = shiftDate(oldDate);
            if (newDate.length() == 0) {
                continue;
            }
            File[] cacheFiles = cacheDir.listFiles();
            if (cacheFiles != null) {
                String prefix = "manual_" + oldDate + "_";
                for (File f : cacheFiles) {
                    if (f.getName().startsWith(prefix)) {
                        File target = new File(cacheDir,
                                "manual_" + newDate + "_" + f.getName().substring(prefix.length()));
                        if (!target.exists() && f.renameTo(target)) {
                            changed = true;
                        }
                    }
                }
            }
            File thumb = new File(thumbsDir, oldDate + ".jpg");
            if (thumb.isFile()) {
                File target = new File(thumbsDir, newDate + ".jpg");
                if (!target.exists() && thumb.renameTo(target)) {
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static void collectCacheDates(File dir, Set<String> dates) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith("manual_") && name.length() > 16) {
                String date = name.substring(7, 15);
                if (isDate(date)) {
                    dates.add(date);
                }
            }
        }
    }

    private static void collectThumbDates(File dir, Set<String> dates) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            String name = f.getName();
            if (name.length() == 12 && name.endsWith(".jpg")) {
                String date = name.substring(0, 8);
                if (isDate(date)) {
                    dates.add(date);
                }
            }
        }
    }

    private static boolean isDate(String value) {
        if (value == null || value.length() != 8) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static List<ManualEntry> withoutDates(List<ManualEntry> list, Set<String> drop) {
        List<ManualEntry> out = new ArrayList<>();
        for (ManualEntry e : list) {
            if (!drop.contains(e.startdate)) {
                out.add(e);
            }
        }
        return out;
    }

    // ------------------------------------------------------------ cached metadata
    // 1.2.4 caches the display metadata next to the JPEG cache. This keeps the
    // wallpaper name visible after Bing has dropped the entry from its history.

    /** Metadata saved when a wallpaper JPEG was downloaded/applied, keyed by startdate. */
    public static Map<String, ManualEntry> loadMeta(Context context) {
        Map<String, ManualEntry> map = new LinkedHashMap<>();
        for (ManualEntry e : read(metaFile(context))) {
            if (e.startdate.length() > 0) {
                map.put(e.startdate, e);
            }
        }
        return map;
    }

    public static void saveMeta(Context context, ManualEntry entry) {
        if (entry == null) {
            return;
        }
        List<ManualEntry> one = new ArrayList<>();
        one.add(entry);
        saveMetaAll(context, one);
    }

    /** Merge metadata records; non-empty fields from the new record win. */
    public static void saveMetaAll(Context context, List<ManualEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return;
        }
        synchronized (ManualStore.class) {
            Map<String, ManualEntry> map = loadMeta(context);
            boolean changed = false;
            for (ManualEntry e : entries) {
                if (e == null || e.startdate == null || e.startdate.length() == 0
                        || !hasAnyMeta(e)) {
                    continue;
                }
                ManualEntry old = map.get(e.startdate);
                ManualEntry merged = mergeMeta(old, e);
                if (old == null || !sameMeta(old, merged)) {
                    map.put(e.startdate, merged);
                    changed = true;
                }
            }
            if (changed) {
                write(metaFile(context), new ArrayList<>(map.values()));
            }
        }
    }

    public static void removeMeta(Context context, Collection<String> dates) {
        if (dates == null || dates.isEmpty()) {
            return;
        }
        synchronized (ManualStore.class) {
            Map<String, ManualEntry> map = loadMeta(context);
            boolean changed = false;
            for (String date : dates) {
                if (date != null && map.remove(date) != null) {
                    changed = true;
                }
            }
            if (changed) {
                write(metaFile(context), new ArrayList<>(map.values()));
            }
        }
    }

    private static boolean hasAnyMeta(ManualEntry e) {
        if (nonEmpty(e.host) || nonEmpty(e.urlbase) || nonEmpty(e.copyright)
                || nonEmpty(e.titleEn) || nonEmpty(e.copyrightEn)) {
            return true;
        }
        // Do not persist the internal placeholder as if it were the real name.
        return nonEmpty(e.title) && !ManualEntry.PLACEHOLDER_TITLE.equals(e.title);
    }

    private static boolean nonEmpty(String s) {
        return s != null && s.length() > 0;
    }

    private static ManualEntry mergeMeta(ManualEntry old, ManualEntry add) {
        if (old == null) {
            ManualEntry entry = new ManualEntry(add.startdate, add.host, add.urlbase,
                    add.title, add.copyright);
            entry.titleEn = add.titleEn == null ? "" : add.titleEn;
            entry.copyrightEn = add.copyrightEn == null ? "" : add.copyrightEn;
            entry.marketDate = add.marketDate == null ? "" : add.marketDate;
            return entry;
        }
        ManualEntry merged = new ManualEntry(add.startdate,
                nonEmpty(add.host) ? add.host : old.host,
                nonEmpty(add.urlbase) ? add.urlbase : old.urlbase,
                nonEmpty(add.title) ? add.title : old.title,
                nonEmpty(add.copyright) ? add.copyright : old.copyright);
        merged.titleEn = nonEmpty(add.titleEn) ? add.titleEn : old.titleEn;
        merged.copyrightEn = nonEmpty(add.copyrightEn) ? add.copyrightEn : old.copyrightEn;
        merged.marketDate = nonEmpty(add.marketDate) ? add.marketDate : old.marketDate;
        return merged;
    }

    private static boolean sameMeta(ManualEntry a, ManualEntry b) {
        return eq(a.startdate, b.startdate) && eq(a.host, b.host)
                && eq(a.urlbase, b.urlbase) && eq(a.title, b.title)
                && eq(a.copyright, b.copyright) && eq(a.titleEn, b.titleEn)
                && eq(a.copyrightEn, b.copyrightEn) && eq(a.marketDate, b.marketDate);
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    /** Copy a legacy shared selection to the lock channel exactly once. */
    public static void migrateLegacy(Context context) {
        Config cfg = Config.get(context);
        if (cfg.manualLockMigrated()) {
            return;
        }
        synchronized (ManualStore.class) {
            if (cfg.manualLockMigrated()) {
                return;
            }
            try {
                List<ManualEntry> home = read(homeFile(context));
                File lock = lockFile(context);
                if (!lock.isFile() && !home.isEmpty()) {
                    write(lock, home);
                }
                // The legacy shared selection was applied to both screens, so
                // pair it even if a previous process died between writing the
                // lock file and persisting the pair flag.
                if (!home.isEmpty() && !cfg.manualPair()) {
                    cfg.setManualPair(true);
                }
                // Only mark migration complete once the lock file exists (or
                // there was nothing to migrate); otherwise retry next time.
                if (lock.isFile() || home.isEmpty()) {
                    cfg.setManualLockMigrated(true);
                }
            } catch (Throwable t) {
                Log.w("ManualStore", "migrating legacy manual selection failed: " + t);
            }
        }
    }

    private static List<ManualEntry> read(File f) {
        List<ManualEntry> list = new ArrayList<>();
        if (!f.isFile()) {
            return list;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t", -1);
                if (p.length < 3 || p[0].length() == 0) {
                    continue;
                }
                // Cache-only entries legitimately have empty host/urlbase; keep
                // them so an old cached wallpaper can stay selected/rotated.
                ManualEntry entry = new ManualEntry(p[0], p[1], p[2],
                        p.length > 3 ? p[3] : "", p.length > 4 ? p[4] : "");
                if (p.length > 5) {
                    entry.titleEn = p[5];
                }
                if (p.length > 6) {
                    entry.copyrightEn = p[6];
                }
                if (p.length > 7) {
                    entry.marketDate = p[7];
                }
                list.add(entry);
            }
        } catch (Throwable ignored) {
        } finally {
            Digest.close(r);
        }
        return list;
    }

    private static void write(File dst, List<ManualEntry> list) {
        File tmp = new File(dst.getParentFile(), dst.getName() + ".tmp."
                + Thread.currentThread().getId() + "." + System.nanoTime());
        BufferedWriter w = null;
        try {
            w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8"));
            for (ManualEntry e : list) {
                w.write(clean(e.startdate) + "\t" + clean(e.host) + "\t" + clean(e.urlbase)
                        + "\t" + clean(e.title) + "\t" + clean(e.copyright)
                        + "\t" + clean(e.titleEn) + "\t" + clean(e.copyrightEn)
                        + "\t" + clean(e.marketDate));
                w.newLine();
            }
            w.flush();
        } catch (Throwable t) {
            Digest.close(w);
            return;
        }
        Digest.close(w);
        if (!tmp.renameTo(dst)) {
            //noinspection ResultOfMethodCallIgnored
            dst.delete();
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(dst);
        }
    }

    /** Small thumbnail (smart-cropped by Bing) used in the picker list. */
    public static String thumbUrl(ManualEntry e) {
        if (e == null || !e.hasRemote()) {
            return null;
        }
        return e.host + e.urlbase + "_UHD.jpg&w=320&h=180&c=7&rs=1&qlt=75";
    }

    private static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }
}
