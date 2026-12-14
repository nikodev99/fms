package org.gu.fms.server.settings.api;

import org.gu.fms.domain.fund.DistributionMode;
import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * GET/PUT /api/settings/funds (owner, Standard).
 *
 * @param loansFunded  the collections fill the Emprunts GL with the instalments' share (true by default); false: a loan
 *                     paid from elsewhere (the owner's own money, another business) — nothing is owed to the GL,
 *                     nothing goes to it, the instalments are paid by the owner's (ADR SaaS-013)
 * @param distribution how the collections are shared out among the envelopes (ADR SaaS-014): DAY_DUES (default),
 *                     DAY_DUES_THEN_LATE or PRIORITY
 */
public record FundPolicyForm(Long version, Boolean loansFunded, DistributionMode distribution)
        implements VersionedRequest {
}
