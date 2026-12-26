package com.bingwall;

/** One Bing history / cached wallpaper entry shown in the manual picker. */
public final class ManualEntry {

    /** Stored placeholder for cached wallpapers whose Bing metadata is unknown. */
    public static final String PLACEHOLDER_TITLE = "已缓存壁纸";

    /**
     * Stable identity and display key. Since 2.2.0 this is the local calendar date
     * of the selected market (e.g. 20261226 for both the CN and GB variants of
     * Bing's 26 December 2026 image), not the API's UTC startdate label.
     */
    public String startdate = "";
    public String host = "";
    public String urlbase = "";
    public String title = "";
    public String copyright = "";
    /** Metadata kept for the other supported market (British English). */
    public String titleEn = "";
    public String copyrightEn = "";
    /** Display date in the selected market, e.g. 2026-12-26; empty for legacy rows. */
    public String marketDate = "";

    /** UI-only metadata: total bytes of the cached full-size JPEGs for this date. */
    public long cacheBytes = 0L;
    public boolean cached = false;
    /** UI-only: this cached wallpaper is no longer in Bing's history and may be deleted. */
    public boolean deletable = false;

    public ManualEntry() {
    }

    public ManualEntry(String startdate, String host, String urlbase, String title, String copyright) {
        this.startdate = startdate == null ? "" : startdate;
        this.host = host == null ? "" : host;
        this.urlbase = urlbase == null ? "" : urlbase;
        this.title = title == null ? "" : title;
        this.copyright = copyright == null ? "" : copyright;
    }

    public static ManualEntry fromBing(Bing.Info info, String region) {
        if (info == null) {
            return new ManualEntry();
        }
        String localDate = Bing.localDate(info, region);
        if (localDate.length() == 0) {
            localDate = info.startdate;
        }
        ManualEntry entry = new ManualEntry(localDate, info.host, info.urlbase, "", "");
        entry.setTitleFor(region, info.title);
        entry.setCopyrightFor(region, info.copyright);
        entry.marketDate = localDate;
        return entry;
    }

    public void applyBingMeta(Bing.Info info, String region) {
        if (info == null) {
            return;
        }
        setTitleFor(region, info.title);
        setCopyrightFor(region, info.copyright);
        String local = Bing.localDate(info, region);
        if (local.length() == 10) {
            marketDate = local;
        }
    }

    public String titleFor(String region) {
        return Config.REGION_GB.equals(region) ? titleEn : title;
    }

    public String copyrightFor(String region) {
        return Config.REGION_GB.equals(region) ? copyrightEn : copyright;
    }

    public void setTitleFor(String region, String value) {
        String v = value == null ? "" : value;
        if (Config.REGION_GB.equals(region)) {
            titleEn = v;
        } else {
            title = v;
        }
    }

    public void setCopyrightFor(String region, String value) {
        String v = value == null ? "" : value;
        if (Config.REGION_GB.equals(region)) {
            copyrightEn = v;
        } else {
            copyright = v;
        }
    }

    public String localDate() {
        return dateText();
    }

    public String dateText() {
        if (marketDate != null && marketDate.length() == 10) {
            return marketDate;
        }
        if (startdate != null && startdate.length() == 8) {
            return startdate.substring(0, 4) + "-" + startdate.substring(4, 6)
                    + "-" + startdate.substring(6, 8);
        }
        return startdate == null ? "" : startdate;
    }

    /** True when this entry carries enough Bing metadata to download it again. */
    public boolean hasRemote() {
        return host != null && host.length() > 0
                && urlbase != null && urlbase.length() > 0;
    }
}
