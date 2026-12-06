package org.gu.fms.server.platform.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Where a request comes from, for the security trail and the session list. Behind a reverse proxy, set
 * {@code server.forward-headers-strategy: native} so {@code getRemoteAddr()} is the client, not the proxy.
 */
public record ClientInfo(String ipAddress, String userAgent) {

    private static final int IP_MAX = 45;
    private static final int AGENT_MAX = 255;

    public static final ClientInfo UNKNOWN = new ClientInfo(null, null);

    public static ClientInfo of(HttpServletRequest request) {
        return new ClientInfo(cut(request.getRemoteAddr(), IP_MAX), cut(request.getHeader("User-Agent"), AGENT_MAX));
    }

    private static String cut(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
