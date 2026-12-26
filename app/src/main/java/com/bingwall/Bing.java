package com.bingwall;

import java.io.IOException;
import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bing "image of the day" API helpers. Pure Java, unit-testable on a desktop JVM.
 *
 * API: https://cn.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=zh-CN
 * Response contains e.g.
 *   "urlbase":"/th?id=OHR.RoseIsland_ZH-CN6477140814"
 *   "startdate":"20261109"
 * The UHD variant is  <host><urlbase>_UHD.jpg   (3840x2160).
 * Bing's image proxy can also crop/resize server side, e.g.
 *   <host><urlbase>_UHD.jpg&w=1080&h=2400&c=7&rs=1&qlt=95
 * returns exactly 1080x2400 (smart crop, c=7).
 */
public final class Bing {

    /** Hosts used for the Chinese market; global Bing is the fallback. */
    public static final String[] HOSTS = {"https://cn.bing.com", "https://www.bing.com"};
    private static final String[] GLOBAL_HOSTS = {"https://www.bing.com"};

    private static final Pattern P_URLBASE = Pattern.compile("\"urlbase\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern P_STARTDATE = Pattern.compile("\"startdate\"\\s*:\\s*\"(\\d{8})\"");
    private static final Pattern P_URL = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern P_COPYRIGHT = Pattern.compile("\"copyright\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern P_TITLE = Pattern.compile("\"title\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern P_FULLSTARTDATE = Pattern.compile("\"fullstartdate\"\\s*:\\s*\"(\\d{12})\"");
    private static final Pattern P_ENDDATE = Pattern.compile("\"enddate\"\\s*:\\s*\"(\\d{8})\"");

    private static String acceptLanguage(String market) {
        return "en-GB".equals(market)
                ? "en-GB,en;q=0.9"
                : "zh-CN,zh;q=0.9,en;q=0.8";
    }

    private Bing() {
    }

    public static final class Info {
        public String host;
        public String urlbase;
        public String startdate;
        public String url;
        public String copyright;
        public String title;
        public String fullstartdate = "";
        public String enddate = "";

        public String dateForDisplay() {
            if (startdate != null && startdate.length() == 8) {
                return startdate.substring(0, 4) + "-" + startdate.substring(4, 6)
                        + "-" + startdate.substring(6, 8);
            }
            return "";
        }
    }

    /** Fetch today's image metadata; throws IOException on any failure. */
    public static Info fetch(String host, String mkt) throws IOException {
        return fetch(host, mkt, System.currentTimeMillis() + 60000L);
    }

    /** Deadline-aware variant used by Updater (bounded by the caller's window). */
    public static Info fetch(String host, String mkt, long deadline) throws IOException {
        String api = host + "/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=" + urlEncode(mkt);
        String json = Http.getString(api, 256 * 1024, deadline, acceptLanguage(mkt));
        String urlbase = firstGroup(P_URLBASE, json);
        if (urlbase == null || !isSafeUrlbase(urlbase)) {
            throw new IOException("no valid urlbase in Bing response from " + host + "/" + mkt);
        }
        Info info = new Info();
        info.host = host;
        info.urlbase = urlbase;
        info.startdate = firstGroup(P_STARTDATE, json);
        String rawUrl = firstGroup(P_URL, json);
        if (rawUrl != null) {
            info.url = host + rawUrl;
        }
        info.copyright = unescape(firstGroup(P_COPYRIGHT, json));
        info.title = unescape(firstGroup(P_TITLE, json));
        info.fullstartdate = firstGroup(P_FULLSTARTDATE, json);
        info.enddate = firstGroup(P_ENDDATE, json);
        return info;
    }

    /**
     * Try all host/market combinations; Chinese market first. Throws the last
     * IOException when everything fails.
     */
    public static Info fetchAny() throws IOException {
        return fetchAny("zh-CN", System.currentTimeMillis() + 90000L);
    }

    /** Deadline-aware variant: gives up as soon as the budget is exhausted. */
    public static Info fetchAny(long deadline) throws IOException {
        return fetchAny("zh-CN", deadline);
    }

    /** Fetch today's image for one market; never silently switch to another market. */
    public static Info fetchAny(String market, long deadline) throws IOException {
        if (market == null || market.length() == 0) {
            market = "zh-CN";
        }
        String[] hosts = "zh-CN".equals(market) ? HOSTS : GLOBAL_HOSTS;
        IOException last = null;
        for (String host : hosts) {
            try {
                Info info = fetch(host, market, deadline);
                if (matchesMarket(info, market)) {
                    return info;
                }
                last = new IOException("Bing returned a different market for " + market);
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("no Bing host reachable");
    }

    /**
     * Fetch the available Bing history (the official API only exposes roughly
     * the last 15 days, including today).
     */
    public static List<Info> fetchHistory(long deadline) throws IOException {
        return fetchHistory("zh-CN", deadline);
    }

    public static List<Info> fetchHistory(String market, long deadline) throws IOException {
        if (market == null || market.length() == 0) {
            market = "zh-CN";
        }
        List<Info> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        IOException last = null;
        String[] hosts = "zh-CN".equals(market) ? HOSTS : GLOBAL_HOSTS;
        for (String host : hosts) {
            for (int idx = 0; idx <= 16; idx += 8) {
                if (System.currentTimeMillis() > deadline) {
                    break;
                }
                try {
                    String api = host + "/HPImageArchive.aspx?format=js&idx=" + idx
                            + "&n=8&mkt=" + urlEncode(market);
                    String json = Http.getString(api, 512 * 1024, deadline,
                            acceptLanguage(market));
                    int before = out.size();
                    parseHistoryPage(json, host, out, seen, market);
                    if (out.size() == before) {
                        break;
                    }
                } catch (IOException e) {
                    last = e;
                    break;
                }
            }
            if (!out.isEmpty()) {
                break;
            }
        }
        if (out.isEmpty() && last != null) {
            throw last;
        }
        return out;
    }

    private static void parseHistoryPage(String json, String host, List<Info> out, Set<String> seen,
                                         String market) {
        Matcher m = Pattern.compile("\\{[^{}]*\\}").matcher(json);
        while (m.find()) {
            String obj = m.group();
            String urlbase = firstGroup(P_URLBASE, obj);
            if (urlbase == null || !isSafeUrlbase(urlbase)) {
                continue;
            }
            Info info = new Info();
            info.host = host;
            info.urlbase = urlbase;
            info.startdate = firstGroup(P_STARTDATE, obj);
            String rawUrl = firstGroup(P_URL, obj);
            if (rawUrl != null) {
                info.url = host + rawUrl;
            }
            info.title = unescape(firstGroup(P_TITLE, obj));
            info.copyright = unescape(firstGroup(P_COPYRIGHT, obj));
            info.fullstartdate = firstGroup(P_FULLSTARTDATE, obj);
            info.enddate = firstGroup(P_ENDDATE, obj);
            if (!matchesMarket(info, market)) {
                continue;
            }
            if (info.startdate == null || info.startdate.length() != 8) {
                continue;
            }
            if (!seen.add(info.startdate)) {
                continue;
            }
            out.add(info);
        }
    }

    /** True when the image URL belongs to the requested market (e.g. _EN-GB or _ZH-CN). */
    public static boolean matchesMarket(Info info, String market) {
        if (info == null || info.urlbase == null || market == null) {
            return false;
        }
        return imageKey(info.urlbase).length() > 0
                && info.urlbase.toUpperCase(Locale.US)
                .contains("_" + market.toUpperCase(Locale.US));
    }

    /** Stable image identity shared by all localized market variants. */
    public static String imageKey(String urlbase) {
        if (urlbase == null) {
            return "";
        }
        int start = urlbase.indexOf("OHR.");
        if (start < 0) {
            return "";
        }
        String identity = urlbase.substring(start);
        return identity.replaceFirst("_([A-Z]{2}(-[A-Z]{2})?|ROW)\\d*$", "");
    }

    /** Local calendar date of a market image (fullstartdate is the market's UTC midnight). */
    public static String localDate(Info info, String region) {
        if (info == null) {
            return "";
        }
        if (info.fullstartdate != null && info.fullstartdate.length() == 12) {
            try {
                SimpleDateFormat utc = new SimpleDateFormat("yyyyMMddHHmm", Locale.US);
                utc.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date date = utc.parse(info.fullstartdate);
                SimpleDateFormat local = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                local.setTimeZone(TimeZone.getTimeZone(Config.timeZoneForRegion(region)));
                return local.format(date);
            } catch (ParseException ignored) {
            }
        }
        return info.dateForDisplay();
    }

    /** Full 3840x2160 UHD image, untouched. */
    public static String uhdUrl(String host, Info info) {
        return host + info.urlbase + "_UHD.jpg";
    }

    /**
     * Server-side "smart crop + resize" of the UHD source to exactly w x h.
     * Used to get a wallpaper that perfectly matches the phone screen aspect
     * ratio (avoids the system cropping a 16:9 photo into a narrow strip).
     */
    public static String screenCropUrl(String host, Info info, int w, int h) {
        return host + info.urlbase + "_UHD.jpg&w=" + w + "&h=" + h + "&c=7&rs=1&qlt=95";
    }

    /** Bing's own portrait variant, 1080x1920. */
    public static String portrait1080Url(String host, Info info) {
        return host + info.urlbase + "_1080x1920.jpg";
    }

    // Visible for tests.
    public static boolean isSafeUrlbase(String urlbase) {
        if (urlbase == null || urlbase.length() < 8 || urlbase.length() > 300) {
            return false;
        }
        if (!urlbase.startsWith("/th?id=")) {
            return false;
        }
        for (int i = 0; i < urlbase.length(); i++) {
            char c = urlbase.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || "_-./?=&%+:,".indexOf(c) >= 0;
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    static String firstGroup(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    static String urlEncode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    static String unescape(String s) {
        if (s == null) {
            return null;
        }
        return s.replace("\\/", "/")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\");
    }
}
