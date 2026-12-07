package org.gu.fms.server.subscription;

import java.util.List;

/**
 * Feature keys of the FMS catalogue (gu-subscription) that the code gates. The plan that includes each one is
 * configured in application.yml ({@code gu.subscription.catalog}), never here: this class only names the keys.
 * <p>
 * Basic features are not listed: every plan has them, so nothing is gated (application.yml: Basic features = []).
 */
public final class FmsFeatures {

    /**
     * Repair threshold per vehicle, default threshold and "close to threshold" alert, vehicle replacement
     * assessment (decision of 06/12/2026: Standard).
     */
    public static final String REPAIR_THRESHOLD = "repair_threshold";

    /**
     * Provision bases beyond the Basic ones: % after driver pay, fixed amount per vehicle, amount per km
     * (Basic: % of collections and fixed monthly amount).
     */
    public static final String ADVANCED_PROVISIONS = "advanced_provisions";

    /** Features shown by Settings (locked fields carry the plans that unlock them). */
    public static final List<String> SETTINGS = List.of(REPAIR_THRESHOLD, ADVANCED_PROVISIONS);

    private FmsFeatures() {
    }
}
