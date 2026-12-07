package org.gu.fms.server.account;

import org.gu.fms.domain.security.AccountRules;
import org.gu.fms.server.account.api.AccountViews;
import org.gu.fms.server.platform.mail.EmailTemplates;
import org.gu.fms.server.platform.mail.MailOutbox;
import org.gu.fms.server.platform.security.ClientInfo;
import org.gu.fms.server.platform.security.PasswordHasher;
import org.gu.fms.server.platform.security.SecretTokens;
import org.gu.fms.server.platform.security.SecurityProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Sign-in: password, then (if the user turned it on) a 6-digit code sent by e-mail; refresh and logout.
 * <p>
 * Password checks run outside any transaction (Argon2 is slow and must not hold a database connection).
 * Failures are written in their own short transaction that commits before the refusal is returned.
 */
@Service
public class AuthService {

    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final SignupRequestRepository signups;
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

    public AuthService(UserAccountRepository users, MembershipRepository memberships, SignupRequestRepository signups,
                       PasswordHasher passwords,
                       LoginFailures failures, EmailCodes codes, Sessions sessions, SecurityEvents events,
                       MailOutbox mail, EmailTemplates templates, MeViews meViews, SecurityProperties properties,
                       TransactionTemplate tx, Clock clock) {
        this.users = users;
        this.memberships = memberships;
        this.signups = signups;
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

    public SignIn login(String rawEmail, String password, ClientInfo client) {
        String email = AccountRules.normalizeEmail(rawEmail);
        if (email == null || password == null || password.isEmpty()) {
            throw AuthException.invalidCredentials();
        }
        Instant now = clock.instant();
        Optional<UserAccountEntity> found = users.findByEmail(email);
        if (found.isEmpty()) {
            // Signed up but never clicked the link: say so, but only to someone who knows the password.
            Optional<String> pending = signups.findByEmailAndExpiresAtAfter(email, now)
                    .map(SignupRequestEntity::getPasswordHash);
            if (pending.isPresent() && passwords.matches(password, pending.get())) {
                throw AuthException.emailNotVerified();
            }
            if (pending.isEmpty()) {
                passwords.burnTime(password);
            }
            throw AuthException.invalidCredentials();
        }
        UserAccountEntity user = found.get();
        if (user.isLocked(now)) {
            throw AuthException.locked(user.getLockedUntil(), now);
        }
        Optional<MembershipEntity> membership = memberships.findByUserId(user.getId());
        Long organisationId = membership.map(MembershipEntity::getOrganisationId).orElse(null);
        if (!passwords.matches(password, user.getPasswordHash())) {
            tx.executeWithoutResult(s -> failures.record(lock(user.getId()), organisationId,
                    SecurityEvents.LOGIN_FAILED, client, now));
            throw AuthException.invalidCredentials();
        }
        if (!user.isActive() || membership.isEmpty()) {
            throw AuthException.accountDisabled();
        }
        // Argon2 is slow: the stronger hash is computed here, outside the transaction, and stored inside it.
        String upgradedHash = passwords.needsUpgrade(user.getPasswordHash()) ? passwords.hash(password) : null;
        if (user.isTwoFactorEnabled()) {
            return tx.execute(s -> {
                if (upgradedHash != null) {
                    lock(user.getId()).upgradePasswordHash(upgradedHash);
                }
                EmailCodes.Issued code = codes.issue(user.getId(), EmailCodes.Purpose.LOGIN, now);
                mail.enqueue(templates.loginCode(user.getEmail(), user.getFullName(), code.code(),
                        properties.codeTtl()));
                events.record(user.getId(), organisationId, SecurityEvents.LOGIN_CODE_SENT, client, null);
                return new SignIn(AccountViews.SignInView.codeRequired(challenge(code, user.getEmail())), null);
            });
        }
        return tx.execute(s -> {
            UserAccountEntity locked = lock(user.getId());
            if (upgradedHash != null) {
                locked.upgradePasswordHash(upgradedHash);
            }
            return completeLogin(locked, membership.get(), client, now);
        });
    }

    /** Second step: the code from the e-mail. */
    public SignIn verifyLoginCode(UUID challengeId, String rawCode, ClientInfo client) {
        String code = SecretTokens.normalizeCode(rawCode);
        Instant now = clock.instant();
        Outcome<SignIn> outcome = tx.execute(s -> {
            EmailCodes.Check check = codes.check(challengeId, EmailCodes.Purpose.LOGIN, code, now);
            if (check instanceof EmailCodes.Check.Unusable) {
                return Outcome.<SignIn>refused(AuthException.codeExpired());
            }
            long userId = check instanceof EmailCodes.Check.Valid(long id) ? id : ((EmailCodes.Check.Wrong) check).userId();
            UserAccountEntity user = lock(userId);
            Optional<MembershipEntity> membership = memberships.findByUserId(userId);
            Long organisationId = membership.map(MembershipEntity::getOrganisationId).orElse(null);
            if (check instanceof EmailCodes.Check.Wrong wrong) {
                Instant lockedUntil = failures.record(user, organisationId, SecurityEvents.LOGIN_CODE_FAILED, client,
                        now);
                return Outcome.<SignIn>refused(lockedUntil != null ? AuthException.locked(lockedUntil, now)
                        : wrong.attemptsLeft() == 0 ? AuthException.codeExpired()
                        : AuthException.codeInvalid(wrong.attemptsLeft()));
            }
            if (user.isLocked(now)) {
                return Outcome.<SignIn>refused(AuthException.locked(user.getLockedUntil(), now));
            }
            if (!user.isActive() || membership.isEmpty()) {
                return Outcome.<SignIn>refused(AuthException.accountDisabled());
            }
            return Outcome.ok(completeLogin(user, membership.get(), client, now));
        });
        return outcome.orThrow();
    }

    public AccountViews.CodeChallengeView resendLoginCode(UUID challengeId) {
        Instant now = clock.instant();
        return tx.execute(s -> {
            EmailCodes.Issued code = codes.resend(challengeId, EmailCodes.Purpose.LOGIN, now);
            UserAccountEntity user = users.findById(code.userId()).orElseThrow(AuthException::codeExpired);
            mail.enqueue(templates.loginCode(user.getEmail(), user.getFullName(), code.code(), properties.codeTtl()));
            return challenge(code, user.getEmail());
        });
    }

    public SignIn refresh(String refreshToken, ClientInfo client) {
        Instant now = clock.instant();
        Outcome<SignIn> outcome = tx.execute(s -> switch (sessions.refresh(refreshToken, client, now)) {
            case Sessions.Refreshed.Ok ok -> Outcome.ok(meViews.authenticated(ok.session(), ok.membership().getUserId()));
            case Sessions.Refreshed.Rejected rejected -> Outcome.<SignIn>refused(rejected.reason());
        });
        return outcome.orThrow();
    }

    /** The user is working in this browser (Settings › Security inactivity). Refused 401 if the session is dead. */
    public void recordActivity(String refreshToken, ClientInfo client) {
        Instant now = clock.instant();
        Sessions.Activity activity = tx.execute(s -> sessions.recordActivity(refreshToken, client, now));
        if (activity == Sessions.Activity.IDLE) {
            throw AuthException.sessionIdle();
        }
        if (activity != Sessions.Activity.RECORDED) {
            throw AuthException.sessionInvalid();
        }
    }

    public void logout(String refreshToken, ClientInfo client) {
        Instant now = clock.instant();
        tx.executeWithoutResult(s -> sessions.logout(refreshToken, now)
                .ifPresent(userId -> events.record(userId, null, SecurityEvents.LOGOUT, client, null)));
    }

    // ------------------------------------------------------------------ internals

    /** @param user locked in the current transaction */
    private SignIn completeLogin(UserAccountEntity user, MembershipEntity membership, ClientInfo client, Instant now) {
        user.recordLogin(now);
        events.record(user.getId(), membership.getOrganisationId(), SecurityEvents.LOGIN_SUCCEEDED, client, null);
        return meViews.authenticated(sessions.start(membership, client, now), user.getId());
    }

    /** The user row, locked until the end of the transaction (users are never deleted). */
    private UserAccountEntity lock(long userId) {
        return users.lockById(userId).orElseThrow(AuthException::sessionInvalid);
    }

    static AccountViews.CodeChallengeView challenge(EmailCodes.Issued code, String email) {
        return new AccountViews.CodeChallengeView(code.id().toString(), AccountViews.maskEmail(email), code.expiresAt(),
                code.resendAt());
    }
}
