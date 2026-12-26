package com.bingwall;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Pure-Java HTTPS client (HttpURLConnection) with manual redirect handling. */
public final class Http {

    public static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";

    public static final int CONNECT_TIMEOUT_MS = 15000;
    public static final int READ_TIMEOUT_MS = 25000;

    /** Budget used by the convenience overloads (tests / standalone calls). */
    private static final long DEFAULT_BUDGET_MS = 90000L;

    private static final int MAX_REDIRECTS = 6;

    private Http() {
    }

    /** GET a small resource (JSON) as UTF-8 text. */
    public static String getString(String url, int maxBytes) throws IOException {
        return getString(url, maxBytes, System.currentTimeMillis() + DEFAULT_BUDGET_MS);
    }

    /**
     * Deadline-aware variant: connect/read timeouts shrink with the remaining
     * budget so a BroadcastReceiver-triggered run can never blow past the
     * system's 60 s broadcast window.
     */
    public static String getString(String url, int maxBytes, long deadline) throws IOException {
        return getString(url, maxBytes, deadline, "zh-CN,zh;q=0.9,en;q=0.8");
    }

    /** Variant with an explicit Accept-Language header for localized market metadata. */
    public static String getString(String url, int maxBytes, long deadline,
                                   String acceptLanguage) throws IOException {
        HttpURLConnection conn = open(url, deadline, acceptLanguage);
        try {
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code + " for " + url);
            }
            InputStream in = conn.getInputStream();
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream(16 * 1024);
                byte[] buf = new byte[8192];
                int n;
                int total = 0;
                while ((n = in.read(buf)) >= 0) {
                    total += n;
                    if (total > maxBytes) {
                        throw new IOException("response too large (>" + maxBytes + " bytes)");
                    }
                    if (System.currentTimeMillis() > deadline) {
                        throw new IOException(L10n.get(R.string.http_read_budget));
                    }
                    out.write(buf, 0, n);
                }
                return out.toString("UTF-8");
            } finally {
                Digest.close(in);
            }
        } finally {
            conn.disconnect();
        }
    }

    /** Download @p url into @p dest atomically (via .part file). */
    public static long download(String url, File dest, long maxBytes) throws IOException {
        return download(url, dest, maxBytes, System.currentTimeMillis() + DEFAULT_BUDGET_MS);
    }

    /**
     * @return number of bytes written
     */
    public static long download(String url, File dest, long maxBytes, long deadline)
            throws IOException {
        HttpURLConnection conn = open(url, deadline, "zh-CN,zh;q=0.9,en;q=0.8");
        File part = new File(dest.getParentFile(), dest.getName() + ".part."
                + Thread.currentThread().getId() + "." + System.nanoTime());
        try {
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code + " for " + url);
            }
            InputStream in = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(part);
            try {
                byte[] buf = new byte[64 * 1024];
                int n;
                long total = 0;
                while ((n = in.read(buf)) >= 0) {
                    total += n;
                    if (total > maxBytes) {
                        throw new IOException("image too large (> " + maxBytes + " bytes)");
                    }
                    if (System.currentTimeMillis() > deadline) {
                        throw new IOException(L10n.get(R.string.http_download_budget));
                    }
                    fos.write(buf, 0, n);
                }
            } finally {
                try {
                    fos.flush();
                } catch (IOException ignored) {
                }
                Digest.close(fos);
                Digest.close(in);
            }
            if (!part.renameTo(dest)) {
                if (dest.exists() && !dest.delete()) {
                    throw new IOException("cannot delete old file " + dest);
                }
                if (!part.renameTo(dest)) {
                    throw new IOException("cannot rename " + part + " -> " + dest);
                }
            }
            return dest.length();
        } finally {
            conn.disconnect();
            if (part.exists() && !part.equals(dest)) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
            }
        }
    }

    private static HttpURLConnection open(String url, long deadline, String acceptLanguage)
            throws IOException {
        String current = url;
        for (int redirect = 0; ; redirect++) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining < 1500L) {
                throw new IOException(L10n.get(R.string.http_network_budget));
            }
            URL u = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) u.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout((int) Math.max(3000L, Math.min(CONNECT_TIMEOUT_MS, remaining)));
            conn.setReadTimeout((int) Math.max(5000L, Math.min(READ_TIMEOUT_MS, remaining)));
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Language",
                    acceptLanguage == null || acceptLanguage.length() == 0
                            ? "zh-CN,zh;q=0.9,en;q=0.8" : acceptLanguage);
            conn.setRequestProperty("Cache-Control", "no-cache");
            conn.setRequestProperty("Connection", "close");
            int code = conn.getResponseCode();
            boolean isRedirect = code == 301 || code == 302 || code == 303
                    || code == 307 || code == 308;
            if (!isRedirect) {
                return conn;
            }
            String location = conn.getHeaderField("Location");
            conn.disconnect();
            if (location == null) {
                throw new IOException("redirect without Location for " + current);
            }
            if (redirect >= MAX_REDIRECTS) {
                throw new IOException("too many redirects for " + url);
            }
            if (location.startsWith("/")) {
                location = u.getProtocol() + "://" + u.getHost() + location;
            }
            current = location;
        }
    }
}
