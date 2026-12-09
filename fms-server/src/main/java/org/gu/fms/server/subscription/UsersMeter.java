package org.gu.fms.server.subscription;

import com.globalunderscore.subscription.core.model.LimitKey;
import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.spi.UsageMeter;
import java.time.Clock;

import org.gu.fms.server.account.InvitationRepository;
import org.gu.fms.server.account.MembershipRepository;
import org.gu.fms.server.account.UserAccountRepository;
import org.springframework.stereotype.Component;

/**
 * Usage of the "users" plan limit: active members (the owner included) plus the invitations still open, which reserve
 * a seat until they are accepted, cancelled or expired. A disabled member frees his seat.
 */
@Component
public class UsersMeter implements UsageMeter {

    public static final LimitKey KEY = LimitKey.of("users");

    private final MembershipRepository memberships;
    private final UserAccountRepository users;
    private final InvitationRepository invitations;
    private final Clock clock;

    public UsersMeter(MembershipRepository memberships, UserAccountRepository users, InvitationRepository invitations,
                      Clock clock) {
        this.memberships = memberships;
        this.users = users;
        this.invitations = invitations;
        this.clock = clock;
    }

    @Override
    public LimitKey limitKey() {
        return KEY;
    }

    @Override
    public long currentUsage(SubscriberId subscriberId) {
        long org = Long.parseLong(subscriberId.value());
        return users.countActiveMembers(org) + invitations.countOpen(org, clock.instant());
    }
}
