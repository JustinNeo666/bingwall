package com.bingwall;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

/** Persistent state of the last applied wallpaper (private to the app). */
public final class State {

    private static final String FILE_NAME = "state.properties";

    public String appliedDate = "";
    public long appliedAt;
    public String startdate = "";
    public String host = "";
    public String urlbase = "";
    public String imageUrl = "";
    public String sha256 = "";
    public long bytes;
    public int width;
    public int height;
    public String imageMode = "";
    public String copyright = "";
    public long lastAttemptAt;
    public int retryCount;
    public String lastError = "";
    public String lastResult = "";
    /** Market region that produced the current applied state; empty for legacy state. */
    public String region = "";
    public int manual;

    public static State load(File dir) {
        State s = new State();
        File f = new File(dir, FILE_NAME);
        if (!f.exists()) {
            return s;
        }
        Properties p = new Properties();
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            p.load(in);
        } catch (Exception e) {
            return s;
        } finally {
            Digest.close(in);
        }
        s.appliedDate = p.getProperty("appliedDate", "");
        s.appliedAt = num(p, "appliedAt");
        s.startdate = p.getProperty("startdate", "");
        s.host = p.getProperty("host", "");
        s.urlbase = p.getProperty("urlbase", "");
        s.imageUrl = p.getProperty("imageUrl", "");
        s.sha256 = p.getProperty("sha256", "");
        s.bytes = num(p, "bytes");
        s.width = (int) num(p, "width");
        s.height = (int) num(p, "height");
        s.imageMode = p.getProperty("imageMode", "");
        s.copyright = p.getProperty("copyright", "");
        s.lastAttemptAt = num(p, "lastAttemptAt");
        s.retryCount = (int) num(p, "retryCount");
        s.lastError = p.getProperty("lastError", "");
        s.lastResult = p.getProperty("lastResult", "");
        s.region = p.getProperty("region", "");
        s.manual = (int) num(p, "manual");
        return s;
    }

    public void save(File dir) {
        Properties p = new Properties();
        p.setProperty("appliedDate", safe(appliedDate));
        p.setProperty("appliedAt", String.valueOf(appliedAt));
        p.setProperty("startdate", safe(startdate));
        p.setProperty("host", safe(host));
        p.setProperty("urlbase", safe(urlbase));
        p.setProperty("imageUrl", safe(imageUrl));
        p.setProperty("sha256", safe(sha256));
        p.setProperty("bytes", String.valueOf(bytes));
        p.setProperty("width", String.valueOf(width));
        p.setProperty("height", String.valueOf(height));
        p.setProperty("imageMode", safe(imageMode));
        p.setProperty("copyright", safe(copyright));
        p.setProperty("lastAttemptAt", String.valueOf(lastAttemptAt));
        p.setProperty("retryCount", String.valueOf(retryCount));
        p.setProperty("lastError", safe(lastError));
        p.setProperty("lastResult", safe(lastResult));
        p.setProperty("region", safe(region));
        p.setProperty("manual", String.valueOf(manual));

        File tmp = new File(dir, FILE_NAME + ".tmp."
                + Thread.currentThread().getId() + "." + System.nanoTime());
        File dst = new File(dir, FILE_NAME);
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            p.store(out, null);
            out.flush();
            try {
                out.getFD().sync();
            } catch (Exception syncIgnored) {
                // best effort; still fall through to the rename
            }
        } catch (Exception ignored) {
            return;
        } finally {
            Digest.close(out);
        }
        if (!tmp.renameTo(dst)) {
            //noinspection ResultOfMethodCallIgnored
            dst.delete();
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(dst);
        }
    }

    /** One-line human readable summary, used by the provider and the UI. */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append("appliedDate=").append(safe(appliedDate))
                .append(" startdate=").append(safe(startdate))
                .append(" size=").append(width).append('x').append(height)
                .append(" bytes=").append(bytes)
                .append(" mode=").append(safe(imageMode))
                .append(" sha256=").append(safe(sha256))
                .append(" retry=").append(retryCount)
                .append(" lastError=").append(safe(lastError))
                .append(" appliedAt=").append(appliedAt);
        return sb.toString();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static long num(Properties p, String key) {
        try {
            return Long.parseLong(p.getProperty(key, "0").trim());
        } catch (Exception e) {
            return 0L;
        }
    }
}
