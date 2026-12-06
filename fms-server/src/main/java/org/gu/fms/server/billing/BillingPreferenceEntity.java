package org.gu.fms.server.billing;

import com.globalunderscore.subscription.core.model.BillingCycle;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;

/**
 * What the owner chose for after the trial ({@code billing_preference}, one row per organisation). {@code autoRenew}
 * is the owner's consent to be charged automatically; it records the plan, cycle and method, the moment of the
 * consent and who gave it. Nothing is charged by FMS itself: GU Pay will read this when it exists.
 */
@Entity
@Table(name = "billing_preference")
public class BillingPreferenceEntity {

    @Id
    @Column(name = "organisation_id")
    private Long organisationId;

    @Column(name = "auto_renew", nullable = false)
    private boolean autoRenew;

    @Column(name = "plan_code", length = 50)
    private String planCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", length = 20)
    private BillingCycle billingCycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "payer_phone", length = 20)
    private String payerPhone;

    @Column(name = "consented_at")
    private Instant consentedAt;

    @Column(name = "consented_by")
    private Long consentedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Wrapper type on purpose: null means "not saved yet", so Spring Data inserts despite the assigned id. */
    @Version
    private Long version;

    protected BillingPreferenceEntity() {
    }

    public BillingPreferenceEntity(long organisationId) {
        this.organisationId = organisationId;
    }

    /**
     * Consent to automatic payment with these terms. The same terms as already agreed keep the original consent
     * (moment and person); new terms are a new consent, now, by {@code userId}.
     */
    void consentToAutoRenew(String plan, BillingCycle cycle, PaymentMethod method, String phone, long userId,
                            Instant now) {
        boolean sameTerms = autoRenew && Objects.equals(planCode, plan) && billingCycle == cycle
                && paymentMethod == method && Objects.equals(payerPhone, phone);
        if (!sameTerms) {
            consentedAt = now;
            consentedBy = userId;
        }
        autoRenew = true;
        planCode = plan;
        billingCycle = cycle;
        paymentMethod = method;
        payerPhone = phone;
        updatedAt = now;
    }

    /** No automatic payment: the terms and the former consent are cleared. */
    void withdrawAutoRenew(Instant now) {
        autoRenew = false;
        planCode = null;
        billingCycle = null;
        paymentMethod = null;
        payerPhone = null;
        consentedAt = null;
        consentedBy = null;
        updatedAt = now;
    }

    public long getOrganisationId() { return organisationId; }
    public boolean isAutoRenew() { return autoRenew; }
    public String getPlanCode() { return planCode; }
    public BillingCycle getBillingCycle() { return billingCycle; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public String getPayerPhone() { return payerPhone; }
    public Instant getConsentedAt() { return consentedAt; }
    public Long getConsentedBy() { return consentedBy; }
    public long getVersion() { return version == null ? 0 : version; }
}
