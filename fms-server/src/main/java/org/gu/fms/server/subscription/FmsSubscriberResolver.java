package org.gu.fms.server.subscription;

import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.spi.SubscriberResolver;
import org.gu.fms.server.tenant.TenantContext;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** The paying account in FMS is the organisation of the current request. */
@Component
public class FmsSubscriberResolver implements SubscriberResolver {

    @Override
    public Optional<SubscriberId> currentSubscriber() {
        return TenantContext.organisationId().map(SubscriberId::of);
    }
}
