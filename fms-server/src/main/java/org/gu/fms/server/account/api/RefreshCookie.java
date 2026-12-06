package org.gu.fms.server.account.api;

import org.gu.fms.server.account.Sessions;
import org.gu.fms.server.platform.security.SecurityProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/**
 * The refresh token lives only in this cookie: HttpOnly (no script can read it), SameSite=Strict (never sent by
 * another site), Secure outside plain-http development, and sent only to {@code /api/auth} (refresh and logout),
 * not with every API call.
 */
@Component
public class RefreshCookie {

    public static final String NAME = "fms_refresh";
    private static final String PATH = "/api/auth";

    private final SecurityProperties properties;
    private final Clock clock;

    public RefreshCookie(SecurityProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public HttpHeaders set(Sessions.IssuedSession session) {
        Duration maxAge = Duration.between(clock.instant(), session.refreshExpiresAt());
        return header(ResponseCookie.from(NAME, session.refreshToken()).maxAge(maxAge));
    }

    public HttpHeaders clear() {
        return header(ResponseCookie.from(NAME, "").maxAge(Duration.ZERO));
    }

    private HttpHeaders header(ResponseCookie.ResponseCookieBuilder builder) {
        ResponseCookie cookie = builder
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Strict")
                .path(PATH)
                .build();
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, cookie.toString());
        return headers;
    }
}
