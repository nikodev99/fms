package org.gu.fms.server.account;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.TextRules;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.security.AccountRules;
import org.gu.fms.server.account.api.TeamViews;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.platform.security.ClientInfo;
import org.gu.fms.server.platform.security.PasswordHasher;
import org.gu.fms.server.platform.security.SecretTokens;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The invitee's side (public endpoints, the link is the credential): read the invitation, then accept it by choosing
 * a name and a password. Accepting creates the account (the click verified the address), the membership with the
 * role chosen by the owner, and signs the new member in.
 */
@Service
public class InvitationService {

    private final InvitationRepository invitations;
    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organisations;
    private final Sessions sessions;
    private final SecurityEvents events;
    private final PasswordHasher passwords;
    private final SecretTokens tokens;
    private final MeViews meViews;
    private final TransactionTemplate tx;
    private final Clock clock;

    public InvitationService(InvitationRepository invitations, UserAccountRepository users,
                             MembershipRepository memberships, OrganizationRepository organisations,
                             Sessions sessions, SecurityEvents events, PasswordHasher passwords, SecretTokens tokens,
                             MeViews meViews, TransactionTemplate tx, Clock clock) {
        this.invitations = invitations;
        this.users = users;
        this.memberships = memberships;
        this.organisations = organisations;
        this.sessions = sessions;
        this.events = events;
        this.passwords = passwords;
        this.tokens = tokens;
        this.meViews = meViews;
        this.tx = tx;
        this.clock = clock;
    }

    /** What the invitation page shows before the invitee chooses his password. */
    public TeamViews.InvitationLookup lookup(String token) {
        InvitationEntity i = usable(token == null ? null
                : invitations.findByTokenHash(tokens.hash(token)).orElse(null), clock.instant());
        String organisation = organisations.findById(i.getOrganisationId()).map(OrganizationEntity::getName).orElse("");
        String inviter = users.findById(i.getInvitedBy()).map(UserAccountEntity::getFullName).orElse("");
        return new TeamViews.InvitationLookup(i.getEmail(), i.getRole(), organisation, inviter, i.getExpiresAt());
    }

    public SignIn accept(String token, String rawFullName, String rawPhone, String password, ClientInfo client) {
        if (token == null || token.isBlank()) {
            throw AuthException.tokenInvalid();
        }
        Instant now = clock.instant();
        String tokenHash = tokens.hash(token);
        InvitationEntity peek = usable(invitations.findByTokenHash(tokenHash).orElse(null), now);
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
        errors.addAll(AccountRules.validatePassword("password", password, peek.getEmail()));
        ValidationException.throwIfAny(errors);
        String hash = passwords.hash(password);
        return tx.execute(status -> {
            InvitationEntity invitation = usable(invitations.lockByTokenHash(tokenHash).orElse(null), now);
            if (users.existsByEmail(invitation.getEmail())) {
                return Outcome.<SignIn>refused(AuthException.tokenInvalid());
            }
            UserAccountEntity user = users.save(UserAccountEntity.invited(invitation.getEmail(), fullName, phone, hash,
                    now));
            long userId = user.getId();
            MembershipEntity membership = memberships.save(new MembershipEntity(userId,
                    invitation.getOrganisationId(), invitation.getRole(), now));
            invitation.accept(userId, now);
            invitations.save(invitation);
            events.record(userId, invitation.getOrganisationId(), SecurityEvents.INVITATION_ACCEPTED, client,
                    Map.of("role", invitation.getRole().name(), "invitedBy", invitation.getInvitedBy()));
            user.recordLogin(now);
            return Outcome.ok(meViews.authenticated(sessions.start(membership, client, now), userId));
        }).orThrow();
    }

    private static InvitationEntity usable(InvitationEntity i, Instant now) {
        if (i == null || !i.isPending()) {
            throw AuthException.tokenInvalid();
        }
        if (!i.getExpiresAt().isAfter(now)) {
            throw AuthException.tokenExpired();
        }
        return i;
    }
}
