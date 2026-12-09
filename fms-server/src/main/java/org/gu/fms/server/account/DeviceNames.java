package org.gu.fms.server.account;

/**
 * Readable name of a device from its User-Agent header, for the list of signed-in devices ("Chrome · Windows").
 * Deliberately coarse: browser family and system only; the full header is never shown.
 */
public final class DeviceNames {

    private DeviceNames() {
    }

    public static String describe(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "Appareil inconnu";
        }
        String ua = userAgent.toLowerCase(java.util.Locale.ROOT);
        String browser;
        if (ua.contains("edg/")) {
            browser = "Edge";
        } else if (ua.contains("opr/") || ua.contains("opera")) {
            browser = "Opera";
        } else if (ua.contains("samsungbrowser")) {
            browser = "Samsung Internet";
        } else if (ua.contains("firefox/") || ua.contains("fxios")) {
            browser = "Firefox";
        } else if (ua.contains("chrome/") || ua.contains("crios")) {
            browser = "Chrome";
        } else if (ua.contains("safari/")) {
            browser = "Safari";
        } else if (ua.contains("okhttp") || ua.contains("expo") || ua.contains("reactnative")) {
            browser = "Application mobile";
        } else {
            browser = "Navigateur";
        }
        String system;
        if (ua.contains("android")) {
            system = "Android";
        } else if (ua.contains("iphone")) {
            system = "iPhone";
        } else if (ua.contains("ipad")) {
            system = "iPad";
        } else if (ua.contains("windows")) {
            system = "Windows";
        } else if (ua.contains("mac os") || ua.contains("macintosh")) {
            system = "macOS";
        } else if (ua.contains("linux")) {
            system = "Linux";
        } else {
            return browser;
        }
        return browser + " · " + system;
    }
}
