package org.gu.fms.server.platform.security;

import org.gu.fms.server.account.UserAccountEntity;
import org.gu.fms.server.account.UserAccountRepository;
import org.springframework.stereotype.Component;

/**
 * Name of the member who records an operation, written on the operation itself (cashier of a collection, author of
 * a transaction, of a daily point or of a closing), as the desktop writes the session's display name. The audit
 * journal keeps the stable actor ({@code user:<id>}).
 */
@Component
public class CurrentUser {

    private final UserAccountRepository users;

    public CurrentUser(UserAccountRepository users) {
        this.users = users;
    }

    public String name() {
        AuthenticatedUser user = AuthenticatedUser.current();
        return users.findById(user.userId()).map(UserAccountEntity::getFullName).orElse(user.actor());
    }
}
