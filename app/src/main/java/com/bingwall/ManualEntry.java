package com.bingwall;

/** One Bing history / cached wallpaper entry shown in the manual picker. */
public final class ManualEntry {

    /** Stored placeholder for cached wallpapers whose Bing metadata is unknown. */
    public static final String PLACEHOLDER_TITLE = "已缓存壁纸";

    public String startdate = "";
    public String host = "";
    public String urlbase = "";
    public String title = "";
    public String copyright = "";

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

    public String dateText() {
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
