package org.gu.fms.server.account;

import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.security.AccountRules;
import org.gu.fms.domain.security.SignUp;
import org.gu.fms.server.org.OrganisationDefaults;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.mail.EmailTemplates;
import org.gu.fms.server.platform.mail.MailOutbox;
import org.gu.fms.server.platform.security.ClientInfo;
import org.gu.fms.server.platform.security.PasswordHasher;
import org.gu.fms.server.platform.security.SecretTokens;
import org.gu.fms.server.platform.security.SecurityProperties;
import org.gu.fms.server.tenant.TenantContext;
import org.gu.fms.server.vehicle.VehicleCategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Self-service sign-up of a fleet owner (ADR SaaS-002):
 * <ol>
 *   <li>the form is validated with the shared {@link AccountRules}; the request is stored with the password hash
 *       and a verification link is e-mailed. Nothing else exists yet;</li>
 *   <li>the click on the link creates, in one transaction, the organisation (with its default settings and categories),
 *       the owner's account and membership, and opens a session. No subscription: the owner chooses next
 *       (trial or paid plan).</li>
 * </ol>
 * The answer to step 1 is the same whether the address is new, already waiting, or already has an account (the
 * owner of the address gets an e-mail saying so): the form cannot be used to find out who is a customer.
 */
@Service
public class SignupService {

    private final SignupRequestRepository signups;
    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organisations;
    private final OrganisationDefaults defaults;
    private final Sessions sessions;
    private final SecurityEvents events;
    private final AuditLog audit;
    private final PasswordHasher passwords;
    private final SecretTokens tokens;
    private final MailOutbox mail;
    private final EmailTemplates templates;
    private final MeViews meViews;
    private final SecurityProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    public SignupService(SignupRequestRepository signups, UserAccountRepository users,
                         MembershipRepository memberships, OrganizationRepository organisations,
                         OrganisationDefaults defaults, Sessions sessions, SecurityEvents events, AuditLog audit,
                         PasswordHasher passwords, SecretTokens tokens, MailOutbox mail, EmailTemplates templates,
                         MeViews meViews, SecurityProperties properties, TransactionTemplate tx, Clock clock) {
        this.signups = signups;
        this.users = users;
        this.memberships = memberships;
        this.organisations = organisations;
        this.defaults = defaults;
        this.sessions = sessions;
        this.events = events;
        this.audit = audit;
        this.passwords = passwords;
        this.tokens = tokens;
        this.mail = mail;
        this.templates = templates;
        this.meViews = meViews;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    /** @return the normalised address, for the "check your inbox" screen */
    public String signUp(SignUp request) {
        SignUp s = AccountRules.normalize(request);
        ValidationException.throwIfAny(AccountRules.validate(s));
        String passwordHash = passwords.hash(s.password());
        Instant now = clock.instant();
        tx.executeWithoutResult(status -> {
            if (users.existsByEmail(s.email())) {
                if (!mail.sentRecently(s.email(), EmailTemplates.ACCOUNT_EXISTS, properties.resendDelay())) {
                    mail.enqueue(templates.accountExists(s.email()));
                }
                return;
            }
            String token = tokens.newToken();
            int stored = signups.upsert(s.email(), s.organisationName(), s.fullName(), s.phone(), passwordHash,
                    tokens.hash(token), now.plus(properties.signupLinkTtl()), now, now.minus(properties.resendDelay()));
            if (stored > 0) {
                mail.enqueue(templates.verifySignup(s.email(), s.fullName(), s.organisationName(), token,
                        properties.signupLinkTtl()));
            }
        });
        return s.email();
    }

    /** New link for a sign-up still waiting. Silent in every other case. */
    public void resend(String rawEmail) {
        String email = AccountRules.normalizeEmail(rawEmail);
        if (email == null) {
            return;
        }
        Instant now = clock.instant();
        tx.executeWithoutResult(status -> signups.lockByEmail(email)
                .filter(p -> !p.sentAfter(now.minus(properties.resendDelay())))
                .ifPresent(p -> {
                    String token = tokens.newToken();
                    p.renewToken(tokens.hash(token), now.plus(properties.signupLinkTtl()), now);
                    mail.enqueue(templates.verifySignup(p.getEmail(), p.getFullName(), p.getOrganisationName(), token,
                            properties.signupLinkTtl()));
                }));
    }

    /** The click on the link: creates the organisation and the owner, and signs them in. */
    public SignIn verify(String token, ClientInfo client) {
        if (token == null || token.isBlank()) {
            throw AuthException.tokenInvalid();
        }
        Instant now = clock.instant();
        return tx.execute(status -> {
            Optional<SignupRequestEntity> found = signups.lockByTokenHash(tokens.hash(token));
            if (found.isEmpty()) {
                throw AuthException.tokenInvalid();
            }
            SignupRequestEntity p = found.get();
            if (p.isExpired(now)) {
                throw AuthException.tokenExpired();
            }
            if (users.existsByEmail(p.getEmail())) {
                signups.delete(p);
                return Outcome.<SignIn>refused(AuthException.tokenInvalid());
            }
            OrganizationEntity organisation = organisations.saveAndFlush(
                    new OrganizationEntity(p.getOrganisationName(), now));
            long organisationId = organisation.getId();
            UserAccountEntity user = users.save(UserAccountEntity.verified(p.getEmail(), p.getFullName(), p.getPhone(),
                    p.getPasswordHash(), now));
            long userId = user.getId();
            MembershipEntity membership = memberships.save(new MembershipEntity(userId, organisationId, Role.OWNER, now));
            TenantContext.callAs(organisationId, "user:" + userId, () -> {
                defaults.seed(organisationId);
                Map<String, Object> created = new LinkedHashMap<>();
                created.put("name", organisation.getName());
                created.put("currency", organisation.getCurrency());
                created.put("timeZone", organisation.getTimeZone());
                created.put("ownerUserId", userId);
                audit.created("organisation", organisationId, created);
                return null;
            });
            signups.delete(p);
            events.record(userId, organisationId, SecurityEvents.SIGNUP_VERIFIED, client, null);
            user.recordLogin(now);
            return Outcome.ok(meViews.authenticated(sessions.start(membership, client, now), userId));
        }).orThrow();
    }
}