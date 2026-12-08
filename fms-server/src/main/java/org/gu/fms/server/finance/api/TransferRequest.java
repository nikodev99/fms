package org.gu.fms.server.finance.api;

import java.time.LocalDate;

/**
 * Body of POST /api/transfers. No PUT: a recorded transfer is reversed as a whole.
 *
 * @param fee bank or Mobile Money fee, minor units, a real expense recorded on the source account; null or 0 = none
 */
public record TransferRequest(LocalDate date, Long fromAccountId, Long toAccountId, Long amount, Long fee,
                              String label, String reference) {
}
