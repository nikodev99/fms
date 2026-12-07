package org.gu.fms.server.account;

import org.gu.fms.server.account.api.AccountViews;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.settings.SecurityPolicyService;
import org.gu.fms.server.tenant.NoTenantException;
import org.springframework.stereotype.Component;

/** Builds the "who am I" view shared by /api/me and every successful sign-in. */
@Component
public class MeViews {

    private final UserAccountRepository users;
    private final MembershipRepository memberships;
    private final OrganizationRepository organisations;
    private final SecurityPolicyService policies;

    public MeViews(UserAccountRepository users, MembershipRepository memberships, OrganizationRepository organisations,
                   SecurityPolicyService policies) {
        this.users = users;
        this.memberships = memberships;
        this.organisations = organisations;
        this.policies = policies;
    }

    public AccountViews.MeView of(long userId) {
        UserAccountEntity user = users.findById(userId).orElseThrow(NoTenantException::new);
        MembershipEntity membership = memberships.findByUserId(userId).orElseThrow(NoTenantException::new);
        return AccountViews.MeView.of(user, membership,
                organisations.findById(membership.getOrganisationId()).orElseThrow(NoTenantException::new),
                policies.policyOf(membership.getOrganisationId()).idleTimeoutMinutes());
    }

    public SignIn authenticated(Sessions.IssuedSession session, long userId) {
        return new SignIn(AccountViews.SignInView.authenticated(session.accessToken(), session.accessExpiresAt(), of(userId)),
                session);
    }
}
