package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

import java.util.List;

/**
 * GET/PUT /api/settings/regional. A PUT reads version, country, currency and timeZone; the other fields are
 * information for the screen, boxed because a PUT leaves them out (Jackson 3 refuses a missing primitive).
 *
 * @param currencyLocked an amount is already recorded: the currency can no longer change
 */
public record RegionalForm(Long version, String country, String currency, String timeZone, Integer currencyDigits,
                           Boolean currencyLocked, List<String> countries, List<CurrencyOption> currencies)
        implements VersionedRequest {

    public record CurrencyOption(String code, int fractionDigits) {
    }
}
