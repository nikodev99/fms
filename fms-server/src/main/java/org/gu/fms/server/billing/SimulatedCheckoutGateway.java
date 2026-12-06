package org.gu.fms.server.billing;

import com.globalunderscore.subscription.core.model.Actor;
import com.globalunderscore.subscription.core.service.BillingService;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * DEV ONLY: stands in for GU Pay so the whole subscription path can be exercised (invoice → payment → active plan).
 * Records the payment at once, with the provider reference {@code SIM-<invoice id>} (idempotent: a double click
 * pays the invoice once) and the actor {@code provider:simulated}, so a simulated payment is never mistaken for a
 * real one. The bean does not exist outside the dev profile.
 */
@Component
@Profile("dev")
public class SimulatedCheckoutGateway implements CheckoutGateway {

    private final BillingService billing;
    private final Clock clock;

    public SimulatedCheckoutGateway(BillingService billing, Clock clock) {
        this.billing = billing;
        this.clock = clock;
    }

    @Override
    public String mode() {
        return "SIMULATED";
    }

    @Override
    public Result start(PaymentRequest request) {
        billing.recordPayment(request.invoice().id(), request.invoice().amount(), request.method().name(),
                "SIM-" + request.invoice().id(), clock.instant(), Actor.provider("simulated"));
        return Result.paid();
    }
}
