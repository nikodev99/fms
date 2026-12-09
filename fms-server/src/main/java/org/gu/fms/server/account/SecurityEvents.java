package org.gu.fms.server.account;

import org.gu.fms.server.platform.security.ClientInfo;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Map;

/**
 * Immutable trail of account events ({@link SecurityEventEntity}): sign-up, logins and failures, codes sent, password
 * and 2FA changes, stolen-session detection. Written in the transaction of the event. Never holds a password, a code
 * or a token.
 */
@Component
public class SecurityEvents {

    public static final String SIGNUP_VERIFIED = "SIGNUP_VERIFIED";
    public static final String LOGIN_SUCCEEDED = "LOGIN_SUCCEEDED";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    public static final String LOGIN_CODE_SENT = "LOGIN_CODE_SENT";
    public static final String LOGIN_CODE_FAILED = "LOGIN_CODE_FAILED";
    public static final String LOGOUT = "LOGOUT";
    public static final String SESSION_REUSE_DETECTED = "SESSION_REUSE_DETECTED";
    public static final String SESSION_IDLE_TIMEOUT = "SESSION_IDLE_TIMEOUT";
    public static final String PASSWORD_RESET_REQUESTED = "PASSWORD_RESET_REQUESTED";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String TWO_FACTOR_ENABLED = "TWO_FACTOR_ENABLED";
    public static final String TWO_FACTOR_DISABLED = "TWO_FACTOR_DISABLED";
    public static final String INVITATION_SENT = "INVITATION_SENT";
    public static final String INVITATION_CANCELLED = "INVITATION_CANCELLED";
    public static final String INVITATION_ACCEPTED = "INVITATION_ACCEPTED";
    public static final String MEMBER_ROLE_CHANGED = "MEMBER_ROLE_CHANGED";
    public static final String MEMBER_DISABLED = "MEMBER_DISABLED";
    public static final String MEMBER_ENABLED = "MEMBER_ENABLED";
    public static final String PROFILE_UPDATED = "PROFILE_UPDATED";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String EMAIL_CHANGE_REQUESTED = "EMAIL_CHANGE_REQUESTED";
    public static final String EMAIL_CHANGED = "EMAIL_CHANGED";
    public static final String SESSION_SIGNED_OUT = "SESSION_SIGNED_OUT";

    private final SecurityEventRepository repository;
    private final JsonMapper json;
    private final Clock clock;

    public SecurityEvents(SecurityEventRepository repository, JsonMapper json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
    }

    public void record(Long userId, Long organisationId, String event, ClientInfo client, Map<String, ?> detail) {
        String detailJson = detail == null || detail.isEmpty() ? null : json.writeValueAsString(detail);
        repository.save(new SecurityEventEntity(userId, organisationId, event, client.ipAddress(), client.userAgent(),
                detailJson, clock.instant()));
    }
}
