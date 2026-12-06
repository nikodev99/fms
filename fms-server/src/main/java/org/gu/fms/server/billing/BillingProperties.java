package org.gu.fms.server.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * {@code fms.billing.*}
 *
 * @param paymentMethods methods offered on the payment screen, in this order
 */
@ConfigurationProperties("fms.billing")
public record BillingProperties(List<PaymentMethod> paymentMethods) {

    public BillingProperties {
        paymentMethods = paymentMethods == null ? List.of() : List.copyOf(paymentMethods);
    }
}
