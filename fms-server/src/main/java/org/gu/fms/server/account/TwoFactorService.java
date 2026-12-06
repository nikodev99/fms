package org.gu.fms.server.account;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.account.api.AccountViews.MeView;
import org.gu.fms.server.account.api.AccountViews.CodeChallengeView;
import org.gu.fms.server.platform.mail.EmailTemplates;
import org.gu.fms.server.platform.mail.MailOutbox;
import org.gu.fms.server.platform.security.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Settings › Security: two-step verification by e-mail code, chosen by each user.
 * <ul>
 *   <li>Turning it on asks for the password, then for a code sent to the address: it is never switched on for a
 *       mailbox that does not receive our e-mails (the user would be locked out).</li>
 *   <li>Turning it off asks for the password.</li>
 *   <li>Either change closes the user's other sessions and is notified by e-mail.</li>
 * </ul>
 * Codes by e-mail protect against a stolen or guessed password, not against a stolen mailbox; an authenticator
 * application (TOTP) would be stronger and can be added as a second method later.
 */
@Service
public class TwoFactorService {

    private final UserAccountRepository users;
    private final PasswordHasher passwords;
    private final LoginFailures failures;
    private final EmailCodes codes;
    private final Sessions sessions;
    private final SecurityEvents events;
    private final MailOutbox mail;
    private final EmailTemplates templates;
    private final MeViews meViews;
    private final SecurityProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    public TwoFactorService(UserAccountRepository users, PasswordHasher passwords, LoginFailures failures,
                            EmailCodes codes, Sessions sessions, SecurityEvents events, MailOutbox mail,
                            EmailTemplates templates, MeViews meViews, SecurityProperties properties,
                            TransactionTemplate tx, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.failures = failures;
        this.codes = codes;
        this.sessions = sessions;
        this.events = events;
        this.mail = mail;
        this.templates = templates;
        this.meViews = meViews;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    public CodeChallengeView startEnable(AuthenticatedUser caller, String password, ClientInfo client) {
        UserAccountEntity user = checkPassword(caller, password, client);
        if (user.isTwoFactorEnabled()) {
            throw ValidationException.of(FieldError.of("twoFactor", "account.twoFactor.alreadyEnabled"));
        }
        Instant now = clock.instant();
        return tx.execute(s -> {
            EmailCodes.Issued code = codes.issue(user.getId(), EmailCodes.Purpose.ENABLE_2FA, now);
            mail.enqueue(templates.enableTwoFactorCode(user.getEmail(), user.getFullName(), code.code(),
                    properties.codeTtl()));
            return AuthService.challenge(code, user.getEmail());
        });
    }

    public CodeChallengeView resendEnableCode(AuthenticatedUser caller, UUID challengeId) {
        Instant now = clock.instant();
        return tx.execute(s -> {
            EmailCodes.Issued code = codes.resend(challengeId, EmailCodes.Purpose.ENABLE_2FA, now);
            if (code.userId() != caller.userId()) {
                throw AuthException.codeExpired();
            }
            UserAccountEntity user = users.findById(caller.userId()).orElseThrow(AuthException::codeExpired);
            mail.enqueue(templates.enableTwoFactorCode(user.getEmail(), user.getFullName(), code.code(),
                    properties.codeTtl()));
            return AuthService.challenge(code, user.getEmail());
        });
    }

    public MeView confirmEnable(AuthenticatedUser caller, UUID challengeId, String rawCode, ClientInfo client) {
        String code = SecretTokens.normalizeCode(rawCode);
        Instant now = clock.instant();
        Outcome<Boolean> outcome = tx.execute(s -> {
            EmailCodes.Check check = codes.check(challengeId, EmailCodes.Purpose.ENABLE_2FA, code, now);
            if (check instanceof EmailCodes.Check.Valid(long userId) && userId == caller.userId()) {
                UserAccountEntity user = users.lockById(caller.userId()).orElseThrow(AuthException::sessionInvalid);
                user.setTwoFactor(true, now);
                sessions.revokeOthers(caller.userId(), caller.sessionId(), RefreshTokenEntity.RevokeReason.TWO_FACTOR_CHANGED, now);
                events.record(caller.userId(), caller.organisationId(), SecurityEvents.TWO_FACTOR_ENABLED, client, null);
                mail.enqueue(templates.twoFactorChanged(user.getEmail(), user.getFullName(), true));
                return Outcome.ok(true);
            }
            if (check instanceof EmailCodes.Check.Wrong(long userId, int attemptsLeft) && userId == caller.userId()) {
                return Outcome.refused(attemptsLeft == 0 ? AuthException.codeExpired()
                        : AuthException.codeInvalid(attemptsLeft));
            }
            return Outcome.<Boolean>refused(AuthException.codeExpired());
        });
        outcome.orThrow();
        return meViews.of(caller.userId());
    }

    public MeView disable(AuthenticatedUser caller, String password, ClientInfo client) {
        UserAccountEntity user = checkPassword(caller, password, client);
        if (!user.isTwoFactorEnabled()) {
            return meViews.of(caller.userId());
        }
        Instant now = clock.instant();
        tx.executeWithoutResult(s -> {
            users.lockById(caller.userId()).orElseThrow(AuthException::sessionInvalid).setTwoFactor(false, now);
            sessions.revokeOthers(caller.userId(), caller.sessionId(), RefreshTokenEntity.RevokeReason.TWO_FACTOR_CHANGED, now);
            events.record(caller.userId(), caller.organisationId(), SecurityEvents.TWO_FACTOR_DISABLED, client, null);
            mail.enqueue(templates.twoFactorChanged(user.getEmail(), user.getFullName(), false));
        });
        return meViews.of(caller.userId());
    }

    /** A wrong password here counts like a failed login: a stolen session cannot try passwords for free. */
    private UserAccountEntity checkPassword(AuthenticatedUser caller, String password, ClientInfo client) {
        UserAccountEntity user = users.findById(caller.userId()).orElseThrow(AuthException::sessionInvalid);
        if (!passwords.matches(password, user.getPasswordHash())) {
            Instant now = clock.instant();
            tx.executeWithoutResult(s -> failures.record(
                    users.lockById(user.getId()).orElseThrow(AuthException::sessionInvalid), caller.organisationId(),
                    SecurityEvents.LOGIN_FAILED, client, now));
            throw ValidationException.of(FieldError.of("password", "account.password.incorrect"));
        }
        return user;
    }
}
