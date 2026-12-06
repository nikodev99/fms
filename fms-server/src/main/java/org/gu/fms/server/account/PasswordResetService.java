package org.gu.fms.server.account;

import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.security.AccountRules;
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

/**
 * "Forgot password": a single-use link valid {@code fms.security.password-reset-ttl}. The request answers the same
 * whether the address exists or not. Choosing the new password closes every open session of the user and unlocks
 * the account (the person proved they read the mailbox).
 */
@Service
public class PasswordResetService {

    private final PasswordResetRepository resets;
    private final UserAccountRepository users;
    private final Sessions sessions;
    private final SecurityEvents events;
    private final PasswordHasher passwords;
    private final SecretTokens tokens;
    private final MailOutbox mail;
    private final EmailTemplates templates;
    private final SecurityProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PasswordResetService(PasswordResetRepository resets, UserAccountRepository users, Sessions sessions, SecurityEvents events,
                                PasswordHasher passwords, SecretTokens tokens, MailOutbox mail,
                                EmailTemplates templates, SecurityProperties properties, TransactionTemplate tx,
                                Clock clock) {
        this.resets = resets;
        this.users = users;
        this.sessions = sessions;
        this.events = events;
        this.passwords = passwords;
        this.tokens = tokens;
        this.mail = mail;
        this.templates = templates;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    public void requestReset(String rawEmail, ClientInfo client) {
        String email = AccountRules.normalizeEmail(rawEmail);
        if (email == null) {
            return;
        }
        Instant now = clock.instant();
        tx.executeWithoutResult(status -> {
            Optional<UserAccountEntity> found = users.findByEmail(email).filter(UserAccountEntity::isActive);
            if (found.isEmpty() || mail.sentRecently(email, EmailTemplates.PASSWORD_RESET, properties.resendDelay())) {
                return;
            }
            UserAccountEntity user = found.get();
            resets.closeOpenLinks(user.getId(), now);
            String token = tokens.newToken();
            resets.save(new PasswordResetEntity(user.getId(), tokens.hash(token),
                    now.plus(properties.passwordResetTtl()), now));
            mail.enqueue(templates.passwordReset(user.getEmail(), user.getFullName(), token,
                    properties.passwordResetTtl()));
            events.record(user.getId(), null, SecurityEvents.PASSWORD_RESET_REQUESTED, client, null);
        });
    }

    public void reset(String token, String newPassword, ClientInfo client) {
        if (token == null || token.isBlank()) {
            throw AuthException.tokenInvalid();
        }
        Instant now = clock.instant();
        String tokenHash = tokens.hash(token);
        // First check the link and the password rule (with the user's address), then hash outside the transaction.
        PasswordResetEntity peek = resets.findByTokenHash(tokenHash).orElseThrow(AuthException::tokenInvalid);
        checkUsable(peek, now);
        UserAccountEntity user = users.findById(peek.getUserId()).filter(UserAccountEntity::isActive)
                .orElseThrow(AuthException::tokenInvalid);
        ValidationException.throwIfAny(AccountRules.validatePassword("password", newPassword, user.getEmail()));
        String hash = passwords.hash(newPassword);

        tx.executeWithoutResult(status -> {
            PasswordResetEntity link = resets.lockByTokenHash(tokenHash).orElseThrow(AuthException::tokenInvalid);
            checkUsable(link, now);
            link.markUsed(now);
            users.lockById(link.getUserId()).orElseThrow(AuthException::tokenInvalid).changePassword(hash, now);
            sessions.revokeAll(link.getUserId(), RefreshTokenEntity.RevokeReason.PASSWORD_RESET, now);
            events.record(link.getUserId(), null, SecurityEvents.PASSWORD_RESET, client, null);
            mail.enqueue(templates.passwordChanged(user.getEmail(), user.getFullName()));
        });
    }

    private static void checkUsable(PasswordResetEntity link, Instant now) {
        if (link.getUsedAt() != null) {
            throw AuthException.tokenInvalid();
        }
        if (!link.getExpiresAt().isAfter(now)) {
            throw AuthException.tokenExpired();
        }
    }
}
