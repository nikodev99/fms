package org.gu.fms.server.account.api;

import org.gu.fms.server.account.MembershipEntity;
import org.gu.fms.server.account.UserAccountEntity;
import org.gu.fms.server.org.OrganizationEntity;

import java.time.Instant;

/** JSON shapes of the account endpoints. Never carry a password hash, a code or a refresh token. */
public final class AccountViews {

    private AccountViews() {
    }

    /** @param currencyDigits decimals of the currency: amounts in the API are minor units (XAF: 0) */
    public record OrganisationView(long id, String name, String currency, int currencyDigits, String timeZone) {
    }

    /** @param idleTimeoutMinutes sign-out after this many minutes without activity (organisation rule, owner) */
    public record MeView(long userId, String fullName, String email, String phone, String role,
                         boolean twoFactorEnabled, OrganisationView organisation, int idleTimeoutMinutes) {

        public static MeView of(UserAccountEntity user, MembershipEntity membership, OrganizationEntity organisation,
                                int idleTimeoutMinutes) {
            return new MeView(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
                    membership.getRole().name(), user.isTwoFactorEnabled(), new OrganisationView(organisation.getId(),
                    organisation.getName(), organisation.getCurrency(), organisation.getCurrencyDigits(),
                    organisation.getTimeZone()), idleTimeoutMinutes);
        }
    }

    /** A code was e-mailed: what the screen needs to ask for it. */
    public record CodeChallengeView(String challengeId, String maskedEmail, Instant expiresAt, Instant resendAt) {
    }

    /**
     * Result of login, code check, sign-up verification and refresh. {@code status} is {@code AUTHENTICATED}
     * (accessToken + me; the refresh token is in the HttpOnly cookie) or {@code CODE_REQUIRED} (challenge).
     */
    public record SignInView(String status, String accessToken, Instant accessTokenExpiresAt, MeView me,
                             CodeChallengeView challenge) {

        public static SignInView authenticated(String accessToken, Instant expiresAt, MeView me) {
            return new SignInView("AUTHENTICATED", accessToken, expiresAt, me, null);
        }

        public static SignInView codeRequired(CodeChallengeView challenge) {
            return new SignInView("CODE_REQUIRED", null, null, null, challenge);
        }
    }

    /** "j•••a@exemple.cg": enough for the user to recognise the address, not enough to harvest it. */
    public static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "•••";
        }
        String local = email.substring(0, at);
        String masked = local.length() <= 2
                ? local.charAt(0) + "•••"
                : local.charAt(0) + "•••" + local.charAt(local.length() - 1);
        return masked + email.substring(at);
    }
}
