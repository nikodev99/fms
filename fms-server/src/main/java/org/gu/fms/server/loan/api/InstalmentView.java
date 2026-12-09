package org.gu.fms.server.loan.api;

import org.gu.fms.domain.loan.InstalmentStatus;

import java.time.LocalDate;

/** An instalment; {@code overdue}: still due and its date is past. */
public record InstalmentView(Long id, int seq, LocalDate dueDate, long principal, long interest, long insurance,
                             long total, long balanceAfter, InstalmentStatus status, boolean overdue, LocalDate paidOn,
                             Long accountId, String accountName) {
}
