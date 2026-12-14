package org.gu.fms.server.settings.api;

import org.gu.fms.server.platform.crud.VersionedRequest;

/**
 * GET/PUT /api/settings/funds (ADR SaaS-013, owner, Standard).
 *
 * @param loansFunded the collections fill the Emprunts GL with the instalments' share (true by default); false: a loan
 *                    paid from elsewhere (the owner's own money, another business) — nothing is owed to the GL, nothing
 *                    goes to it, the instalments are paid by the owner's
 */
public record FundPolicyForm(Long version, Boolean loansFunded) implements VersionedRequest {
}
