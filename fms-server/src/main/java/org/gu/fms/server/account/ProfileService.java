package org.gu.fms.server.account;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.security.AccountRules;
import org.gu.fms.server.account.RefreshTokenEntity.RevokeReason;
import org.gu.fms.server.account.api.TeamViews;
import org.gu.fms.server.employee.EmployeeRepository;
import org.gu.fms.server.platform.mail.EmailTemplates;
import org.gu.fms.server.platform.mail.MailOutbox;
import org.gu.fms.server.platform.security.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The signed-in user's own account (ADR SaaS-008): name and phone, password (the current one is asked; the other
 * devices are signed out), e-mail address (the current password is asked; the new address is used once the link sent
 * to it is opened; the old address is told), signed-in devices (sign one out, or all the others), own activity.
 */
@Service
public class ProfileService {

    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final EmailChangeRepository emailChanges;
    private final RefreshTokenRepository refreshTokens;
    private final SecurityEventRepository eventRepository;
    private final Sessions sessions;
    private final SecurityEvents events;
    private final PasswordHasher passwords;
    private final SecretTokens tokens;
    private final MailOutbox mail;
    private final EmailTemplates templates;
    private final SecurityProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final EmployeeRepository employees;

    public ProfileService(UserAccountRepository users, MembershipRepository memberships,
                          EmailChangeRepository emailChanges, RefreshTokenRepository refreshTokens,
                          SecurityEventRepository eventRepository, Sessions sessions, SecurityEvents events,
                          PasswordHasher passwords, SecretTokens tokens, MailOutbox mail, EmailTemplates templates,
                          SecurityProperties properties, TransactionTemplate tx, Clock clock,
                          EmployeeRepository employees) {
        this.employees = employees;
        this.users = users;
        this.memberships = memberships;
        this.emailChanges = emailChanges;
        this.refreshTokens = refreshTokens;
        this.eventRepository = eventRepository;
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

    public TeamViews.ProfileView profile() {
        AuthenticatedUser caller = AuthenticatedUser.current();
        UserAccountEntity u = users.findById(caller.userId()).orElseThrow();
        Instant now = clock.instant();
        String pending = emailChanges.findOpen(u.getId()).stream().filter(c -> c.isOpen(now))
                .map(EmailChangeEntity::getNewEmail).findFirst().orElse(null);
        return new TeamViews.ProfileView(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), caller.role(),
                u.isTwoFactorEnabled(), pending, u.getLastLoginAt(),
                employees.existsByOrganisationIdAndUserId(caller.organisationId(), u.getId()));
    }

    public TeamViews.ProfileView update(String rawFullName, String rawPhone, ClientInfo client) {
        AuthenticatedUser caller = AuthenticatedUser.current();
        String fullName = TextRules.normalizeSpaces(rawFullName);
        String phone = TextRules.normalizeSpaces(rawPhone);
        List<FieldError> errors = new ArrayList<>();
        TextRules.requireText(errors, "fullName", fullName, AccountRules.NAME_MAX);
        if (fullName != null && fullName.chars().anyMatch(Character::isDigit)) {
            errors.add(FieldError.of("fullName", "user.displayName.digits"));
        }
        if (phone != null) {
            TextRules.phone(errors, "phone", phone);
        }
        ValidationException.throwIfAny(errors);
        tx.executeWithoutResult(_ -> {
            UserAccountEntity u = users.lockById(caller.userId()).orElseThrow();
            u.rename(fullName, phone, clock.instant());
            events.record(u.getId(), caller.organisationId(), SecurityEvents.PROFILE_UPDATED, client, null);
        });
        return profile();
    }

    /** The current password is asked; the other devices are signed out; the address is told. */
    public void changePassword(String current, String next, ClientInfo client) {
        AuthenticatedUser caller = AuthenticatedUser.current();
        UserAccountEntity u = users.findById(caller.userId()).orElseThrow();
        if (current == null || !passwords.matches(current, u.getPasswordHash())) {
            throw ValidationException.of(FieldError.of("currentPassword", "profile.password.wrong"));
        }
        List<FieldError> errors = new ArrayList<>(AccountRules.validatePassword("newPassword", next, u.getEmail()));
        if (errors.isEmpty() && next.equals(current)) {
            errors.add(FieldError.of("newPassword", "profile.password.same"));
        }
        ValidationException.throwIfAny(errors);
        String hash = passwords.hash(next);
        tx.executeWithoutResult(_ -> {
            Instant now = clock.instant();
            UserAccountEntity locked = users.lockById(caller.userId()).orElseThrow();
            locked.changePassword(hash, now);
            sessions.revokeOthers(caller.userId(), caller.sessionId(), RevokeReason.PASSWORD_CHANGED, now);
            events.record(caller.userId(), caller.organisationId(), SecurityEvents.PASSWORD_CHANGED, client, null);
            mail.enqueue(templates.passwordChanged(locked.getEmail(), locked.getFullName()));
        });
    }

    /** The current password is asked; a link goes to the new address (any previous request is cancelled). */
    public TeamViews.ProfileView requestEmailChange(String rawEmail, String password, ClientInfo client) {
        AuthenticatedUser caller = AuthenticatedUser.current();
        UserAccountEntity u = users.findById(caller.userId()).orElseThrow();
        if (password == null || !passwords.matches(password, u.getPasswordHash())) {
            throw ValidationException.of(FieldError.of("password", "profile.password.wrong"));
        }
        String email = AccountRules.normalizeEmail(rawEmail);
        List<FieldError> errors = new ArrayList<>();
        AccountRules.validateEmail(errors, "email", email);
        ValidationException.throwIfAny(errors);
        if (email.equals(u.getEmail())) {
            throw ValidationException.of(FieldError.of("email", "profile.email.same"));
        }
        if (users.existsByEmail(email)) {
            throw ValidationException.of(FieldError.of("email", "profile.email.taken"));
        }
        tx.executeWithoutResult(_ -> {
            Instant now = clock.instant();
            emailChanges.findOpen(u.getId()).forEach(c -> c.cancel(now));
            String token = tokens.newToken();
            emailChanges.save(new EmailChangeEntity(u.getId(), email, tokens.hash(token),
                    now.plus(properties.passwordResetTtl()), now));
            mail.enqueue(templates.emailChange(email, u.getFullName(), token, properties.passwordResetTtl()));
            events.record(u.getId(), caller.organisationId(), SecurityEvents.EMAIL_CHANGE_REQUESTED, client,
                    Map.of("to", email));
        });
        return profile();
    }

    public TeamViews.ProfileView cancelEmailChange() {
        AuthenticatedUser caller = AuthenticatedUser.current();
        tx.executeWithoutResult(_ -> emailChanges.findOpen(caller.userId())
                .forEach(c -> c.cancel(clock.instant())));
        return profile();
    }

    /** Public: the link opened from the new mailbox (it proves the address). */
    public void confirmEmailChange(String token, ClientInfo client) {
        if (token == null || token.isBlank()) {
            throw AuthException.tokenInvalid();
        }
        Instant now = clock.instant();
        tx.execute(_ -> {
            EmailChangeEntity change = emailChanges.lockByTokenHash(tokens.hash(token))
                    .orElseThrow(AuthException::tokenInvalid);
            if (change.getUsedAt() != null || !change.isOpen(now)) {
                throw change.getUsedAt() == null && !change.getExpiresAt().isAfter(now)
                        ? AuthException.tokenExpired() : AuthException.tokenInvalid();
            }
            if (users.existsByEmail(change.getNewEmail())) {
                throw ValidationException.of(FieldError.of("email", "profile.email.taken"));
            }
            UserAccountEntity u = users.lockById(change.getUserId()).filter(UserAccountEntity::isActive)
                    .orElseThrow(AuthException::tokenInvalid);
            String old = u.getEmail();
            u.changeEmail(change.getNewEmail(), now);
            change.use(now);
            Long org = memberships.findByUserId(u.getId()).map(MembershipEntity::getOrganisationId).orElse(null);
            events.record(u.getId(), org, SecurityEvents.EMAIL_CHANGED, client, Map.of("from", old,
                    "to", change.getNewEmail()));
            mail.enqueue(templates.emailChanged(old, u.getFullName(), change.getNewEmail()));
            return null;
        });
    }

    // ------------------------------------------------------------------ devices

    /** One line per device still signed in (newest token of each live family). */
    public List<TeamViews.SessionView> devices() {
        AuthenticatedUser caller = AuthenticatedUser.current();
        Instant now = clock.instant();
        Map<UUID, RefreshTokenEntity> newest = new LinkedHashMap<>();
        for (RefreshTokenEntity t : refreshTokens.findLive(caller.userId(), now)) {
            newest.putIfAbsent(t.getFamilyId(), t);
        }
        List<TeamViews.SessionView> views = new ArrayList<>();
        newest.forEach((family, t) -> views.add(new TeamViews.SessionView(family.toString(),
                DeviceNames.describe(t.getUserAgent()), t.getIpAddress(), refreshTokens.familyStart(family),
                t.lastActivity(), family.equals(caller.sessionId()))));
        return views;
    }

    /** Signs out one other device (the current one signs out with "Sign out"). */
    public void signOut(String familyText, ClientInfo client) {
        AuthenticatedUser caller = AuthenticatedUser.current();
        UUID family;
        try {
            family = UUID.fromString(familyText);
        } catch (IllegalArgumentException e) {
            throw ValidationException.of(FieldError.of(null, "profile.session.unknown"));
        }
        if (family.equals(caller.sessionId())) {
            throw ValidationException.of(FieldError.of(null, "profile.session.current"));
        }
        Instant now = clock.instant();
        boolean mine = refreshTokens.findLive(caller.userId(), now).stream()
                .anyMatch(t -> t.getFamilyId().equals(family));
        if (!mine) {
            throw ValidationException.of(FieldError.of(null, "profile.session.unknown"));
        }
        tx.executeWithoutResult(_ -> {
            refreshTokens.revokeFamily(family, RevokeReason.SIGNED_OUT_REMOTELY, now);
            events.record(caller.userId(), caller.organisationId(), SecurityEvents.SESSION_SIGNED_OUT, client,
                    Map.of("devices", 1));
        });
    }

    public int signOutOthers(ClientInfo client) {
        AuthenticatedUser caller = AuthenticatedUser.current();
        Integer count = tx.execute(_ -> {
            int n = sessions.revokeOthers(caller.userId(), caller.sessionId(), RevokeReason.SIGNED_OUT_REMOTELY,
                    clock.instant());
            events.record(caller.userId(), caller.organisationId(), SecurityEvents.SESSION_SIGNED_OUT, client,
                    Map.of("devices", n));
            return n;
        });
        return count == null ? 0 : count;
    }

    /** The user's own security trail (sign-ins, failures, changes), newest first. */
    public List<TeamViews.ActivityView> activity() {
        AuthenticatedUser caller = AuthenticatedUser.current();
        String name = users.findById(caller.userId()).map(UserAccountEntity::getFullName).orElse(null);
        return eventRepository.findTop100ByUserIdOrderByOccurredAtDesc(caller.userId()).stream()
                .map(e -> TeamViews.activity(e, name)).toList();
    }
}
