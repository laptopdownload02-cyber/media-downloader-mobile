package com.mediadownloader.mobile;

import java.net.URI;
import java.util.Locale;
import java.util.regex.*;

/** Pure Java, testable without Android SDK. */
public final class Rules {
    private Rules() {}
    public static String url(String input) {
        String s = input == null ? "" : input.trim();
        if (s.length() > 8192 || s.chars().anyMatch(c -> c < 33 || c == 127)) throw new IllegalArgumentException("Enter a single HTTPS link");
        URI u = URI.create(s);
        if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null || u.getUserInfo() != null) throw new IllegalArgumentException("Only HTTPS links without embedded credentials are supported");
        return s;
    }
    public static String sharedUrl(String text) {
        Matcher m = Pattern.compile("https://[^\\s<>\\\"']+", Pattern.CASE_INSENSITIVE).matcher(text == null ? "" : text);
        return m.find() ? m.group() : "";
    }
    public static String site(String link) {
        String h = URI.create(url(link)).getHost().toLowerCase(Locale.ROOT);
        if (h.equals("idn.app") || h.endsWith(".idn.app")) return "IDN";
        if (h.equals("showroom-live.com") || h.endsWith(".showroom-live.com")) return "SHOWROOM";
        if (h.equals("youtu.be") || h.equals("youtube.com") || h.endsWith(".youtube.com")) return "YouTube";
        return "Other";
    }
    public static boolean hls(String link) { return URI.create(url(link)).getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8"); }
    public static String format(int height, boolean live) {
        String cap = height > 0 ? "[height<=" + height + "]" : "";
        if (live) return "b" + cap;
        return "bv*" + cap + "+ba/b" + cap;
    }
    public static String safeName(String raw) {
        String s = raw == null ? "Video" : raw.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|%]", "_").trim().replaceAll("^[. ]+|[. ]+$", "");
        if (s.isEmpty()) s = "Video";
        return s.length() > 100 ? s.substring(0,100) : s;
    }
    public static String clock(long ms) {
        long s = Math.max(0,ms)/1000;
        return String.format(Locale.ROOT,"%02d-%02d-%02d",s/3600,s/60%60,s%60);
    }
    public static boolean mediaFile(String name) { return name.toLowerCase(Locale.ROOT).matches(".+\\.(mp4|mkv|webm|ts|m4v|mov|m4a|mp3|opus|aac|3gp)"); }
    public static int parallel(int n) { return Math.max(1, Math.min(3,n)); }
}
