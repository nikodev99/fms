package org.gu.fms.server.account;

import com.globalunderscore.subscription.core.model.LimitCheck;
import com.globalunderscore.subscription.spring.SubscriptionGuard;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.security.AccountRules;
import org.gu.fms.server.account.RefreshTokenEntity.RevokeReason;
import org.gu.fms.server.account.api.TeamViews;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.platform.mail.EmailTemplates;
import org.gu.fms.server.platform.mail.MailOutbox;
import org.gu.fms.server.platform.security.*;
import org.gu.fms.server.subscription.UsersMeter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Team members (decision of 09/12/2026, ADR SaaS-008): the OWNER alone invites, changes a role, disables or enables
 * a member, and reads the members' activity. Version 1: a user belongs to one organisation, so an address that
 * already has an account cannot be invited. Seats: the plan's "users" limit counts active members and open
 * invitations ({@link UsersMeter}).
 */
@Service
public class TeamService {

    /** Validity of an invitation link. */
    static final Duration INVITATION_TTL = Duration.ofDays(7);

    private final MembershipRepository memberships;
    private final UserAccountRepository users;
    private final InvitationRepository invitations;
    private final OrganizationRepository organisations;
    private final SecurityEventRepository eventRepository;
    private final Sessions sessions;
    private final SecurityEvents events;
    private final SecretTokens tokens;
    private final MailOutbox mail;
    private final EmailTemplates templates;
    private final SubscriptionGuard subscription;
    private final Clock clock;

    public TeamService(MembershipRepository memberships, UserAccountRepository users, InvitationRepository invitations,
                       OrganizationRepository organisations, SecurityEventRepository eventRepository,
                       Sessions sessions, SecurityEvents events, SecretTokens tokens, MailOutbox mail,
                       EmailTemplates templates, SubscriptionGuard subscription, Clock clock) {
        this.memberships = memberships;
        this.users = users;
        this.invitations = invitations;
        this.organisations = organisations;
        this.eventRepository = eventRepository;
        this.sessions = sessions;
        this.events = events;
        this.tokens = tokens;
        this.mail = mail;
        this.templates = templates;
        this.subscription = subscription;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public TeamViews.TeamView team() {
        AuthenticatedUser caller = owner();
        Instant now = clock.instant();
        Map<Long, UserAccountEntity> byId = new HashMap<>();
        List<TeamViews.MemberView> members = new ArrayList<>();
        for (MembershipEntity m : memberships.findByOrganisationIdOrderByIdAsc(caller.organisationId())) {
            UserAccountEntity u = users.findById(m.getUserId()).orElseThrow();
            byId.put(u.getId(), u);
            members.add(new TeamViews.MemberView(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), m.getRole(),
                    u.getStatus().name(), u.getLastLoginAt(), u.getId() == caller.userId()));
        }
        List<TeamViews.InvitationView> pending = invitations.findPending(caller.organisationId()).stream()
                .map(i -> new TeamViews.InvitationView(i.getId(), i.getEmail(), i.getRole(),
                        users.findById(i.getInvitedBy()).map(UserAccountEntity::getFullName).orElse(null),
                        i.getCreatedAt(), i.getLastSentAt(), i.getExpiresAt(), !i.getExpiresAt().isAfter(now)))
                .toList();
        LimitCheck seats = subscription.checkLimit(UsersMeter.KEY.value(), 1);
        return new TeamViews.TeamView(members, pending, seats.used(),
                seats.max().isUnlimited() ? null : seats.max().max(), seats.allowed());
    }

    /** Security trail of the members (owner), newest first; {@code userId} narrows it to one member. */
    @Transactional(readOnly = true)
    public List<TeamViews.ActivityView> activity(Long userId) {
        AuthenticatedUser caller = owner();
        Map<Long, String> names = new HashMap<>();
        for (MembershipEntity m : memberships.findByOrganisationIdOrderByIdAsc(caller.organisationId())) {
            users.findById(m.getUserId()).ifPresent(u -> names.put(u.getId(), u.getFullName()));
        }
        if (userId != null && !names.containsKey(userId)) {
            throw new AccessDeniedException("Not a member of this organisation");
        }
        List<SecurityEventEntity> found = userId != null
                ? eventRepository.findTop100ByUserIdOrderByOccurredAtDesc(userId)
                : eventRepository.findTop200ByUserIdInOrderByOccurredAtDesc(names.keySet());
        return found.stream().map(e -> TeamViews.activity(e, names.get(e.getUserId()))).toList();
    }

    // ------------------------------------------------------------------ invitations

    @Transactional
    public TeamViews.InvitationView invite(String rawEmail, Role role, ClientInfo client) {
        AuthenticatedUser caller = owner();
        String email = AccountRules.normalizeEmail(rawEmail);
        List<FieldError> errors = new ArrayList<>();
        AccountRules.validateEmail(errors, "email", email);
        if (role == null || role == Role.OWNER) {
            errors.add(FieldError.of("role", "team.role.invalid"));
        }
        ValidationException.throwIfAny(errors);
        if (users.existsByEmail(email)) {
            throw ValidationException.of(FieldError.of("email", "team.email.hasAccount"));
        }
        Instant now = clock.instant();
        if (invitations.findPending(caller.organisationId()).stream()
                .anyMatch(i -> i.getEmail().equals(email))) {
            throw ValidationException.of(FieldError.of("email", "team.email.alreadyInvited"));
        }
        subscription.ensureWithinLimit(UsersMeter.KEY.value(), 1);
        String token = tokens.newToken();
        InvitationEntity invitation = invitations.save(new InvitationEntity(caller.organisationId(), email, role,
                tokens.hash(token), caller.userId(), now.plus(INVITATION_TTL), now));
        send(caller, invitation, token);
        events.record(caller.userId(), caller.organisationId(), SecurityEvents.INVITATION_SENT, client,
                Map.of("email", email, "role", role.name()));
        return view(invitation, now);
    }

    /** New link (the previous one stops working), valid 7 days from now; refused if no seat is left once expired. */
    @Transactional
    public TeamViews.InvitationView resend(long id, ClientInfo client) {
        AuthenticatedUser caller = owner();
        InvitationEntity invitation = invitations.findByIdAndOrganisationId(id, caller.organisationId())
                .filter(InvitationEntity::isPending)
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "team.invitation.closed")));
        Instant now = clock.instant();
        if (!invitation.getExpiresAt().isAfter(now)) {
            subscription.ensureWithinLimit(UsersMeter.KEY.value(), 1);
        }
        String token = tokens.newToken();
        invitation.resend(tokens.hash(token), now.plus(INVITATION_TTL), now);
        invitations.saveAndFlush(invitation);
        send(caller, invitation, token);
        events.record(caller.userId(), caller.organisationId(), SecurityEvents.INVITATION_SENT, client,
                Map.of("email", invitation.getEmail(), "role", invitation.getRole().name(), "resent", true));
        return view(invitation, now);
    }

    @Transactional
    public void cancel(long id, ClientInfo client) {
        AuthenticatedUser caller = owner();
        InvitationEntity invitation = invitations.findByIdAndOrganisationId(id, caller.organisationId())
                .filter(InvitationEntity::isPending)
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "team.invitation.closed")));
        invitation.cancel(clock.instant());
        invitations.saveAndFlush(invitation);
        events.record(caller.userId(), caller.organisationId(), SecurityEvents.INVITATION_CANCELLED, client,
                Map.of("email", invitation.getEmail()));
    }

    private void send(AuthenticatedUser caller, InvitationEntity invitation, String token) {
        OrganizationEntity org = organisations.findById(caller.organisationId()).orElseThrow();
        String inviter = users.findById(caller.userId()).map(UserAccountEntity::getFullName).orElse("FMS");
        mail.enqueue(templates.invitation(invitation.getEmail(), inviter, org.getName(),
                roleLabel(invitation.getRole()), token, INVITATION_TTL));
    }

    // ------------------------------------------------------------------ members

    /** The member signs in again to get the new role (his sessions are closed). */
    @Transactional
    public TeamViews.MemberView changeRole(long userId, Role role, ClientInfo client) {
        AuthenticatedUser caller = owner();
        MembershipEntity m = member(caller, userId);
        if (role == null || role == Role.OWNER || m.getRole() == Role.OWNER) {
            throw ValidationException.of(FieldError.of("role", "team.role.invalid"));
        }
        if (m.getRole() != role) {
            Role before = m.getRole();
            m.changeRole(role);
            memberships.saveAndFlush(m);
            sessions.revokeAll(userId, RevokeReason.ROLE_CHANGED, clock.instant());
            events.record(userId, caller.organisationId(), SecurityEvents.MEMBER_ROLE_CHANGED, client,
                    Map.of("from", before.name(), "to", role.name(), "by", caller.userId()));
        }
        return memberView(caller, m);
    }

    /** A disabled member cannot sign in; his sessions are closed; his history stays. */
    @Transactional
    public TeamViews.MemberView setActive(long userId, boolean active, ClientInfo client) {
        AuthenticatedUser caller = owner();
        MembershipEntity m = member(caller, userId);
        if (m.getRole() == Role.OWNER) {
            throw ValidationException.of(FieldError.of(null, "team.owner.locked"));
        }
        Instant now = clock.instant();
        UserAccountEntity u = users.lockById(userId).orElseThrow();
        if (u.isActive() != active) {
            if (active) {
                subscription.ensureWithinLimit(UsersMeter.KEY.value(), 1);
            }
            u.setStatus(active ? UserAccountEntity.Status.ACTIVE : UserAccountEntity.Status.DISABLED, now);
            users.saveAndFlush(u);
            if (!active) {
                sessions.revokeAll(userId, RevokeReason.USER_DISABLED, now);
            }
            events.record(userId, caller.organisationId(),
                    active ? SecurityEvents.MEMBER_ENABLED : SecurityEvents.MEMBER_DISABLED, client,
                    Map.of("by", caller.userId()));
        }
        return memberView(caller, m);
    }

    // ------------------------------------------------------------------ helpers

    private AuthenticatedUser owner() {
        AuthenticatedUser caller = AuthenticatedUser.current();
        if (caller.role() != Role.OWNER) {
            throw new AccessDeniedException("Team members are managed by the owner");
        }
        return caller;
    }

    private MembershipEntity member(AuthenticatedUser caller, long userId) {
        return memberships.findByUserId(userId).filter(m -> m.getOrganisationId() == caller.organisationId())
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "team.member.unknown")));
    }

    private TeamViews.MemberView memberView(AuthenticatedUser caller, MembershipEntity m) {
        UserAccountEntity u = users.findById(m.getUserId()).orElseThrow();
        return new TeamViews.MemberView(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), m.getRole(),
                u.getStatus().name(), u.getLastLoginAt(), u.getId() == caller.userId());
    }

    private TeamViews.InvitationView view(InvitationEntity i, Instant now) {
        return new TeamViews.InvitationView(i.getId(), i.getEmail(), i.getRole(), null, i.getCreatedAt(),
                i.getLastSentAt(), i.getExpiresAt(), !i.getExpiresAt().isAfter(now));
    }

    /** French name of a role in e-mails. */
    static String roleLabel(Role role) {
        return switch (role) {
            case OWNER -> "propriétaire";
            case FLEET_MANAGER -> "gestionnaire de flotte";
            case CASHIER -> "caissier";
            case ACCOUNTANT -> "comptable";
        };
    }
}
