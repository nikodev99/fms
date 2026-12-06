package org.gu.fms.server.account.api;

import org.gu.fms.domain.security.SignUp;

import java.util.UUID;

/** JSON bodies of the account endpoints. Records hide passwords from their generated toString(). */
public final class AccountRequests {

    private AccountRequests() {
    }

    public record SignUpRequest(String organisationName, String fullName, String email, String phone,
                                String password) {
        public SignUp toDomain() {
            return new SignUp(organisationName, fullName, email, phone, password);
        }

        @Override
        public String toString() {
            return "SignUpRequest[email=" + email + "]";
        }
    }

    public record EmailRequest(String email) {
    }

    public record TokenRequest(String token) {
    }

    public record LoginRequest(String email, String password) {
        @Override
        public String toString() {
            return "LoginRequest[email=" + email + "]";
        }
    }

    public record ChallengeRequest(String challengeId) {
        public UUID id() {
            return parse(challengeId);
        }
    }

    public record CodeRequest(String challengeId, String code) {
        public UUID id() {
            return parse(challengeId);
        }
    }

    public record ResetPasswordRequest(String token, String password) {
        @Override
        public String toString() {
            return "ResetPasswordRequest[***]";
        }
    }

    public record PasswordRequest(String password) {
        @Override
        public String toString() {
            return "PasswordRequest[***]";
        }
    }

    /** A malformed challenge id is treated like an unknown one (the code check answers code_expired). */
    private static UUID parse(String value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
