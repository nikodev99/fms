package org.gu.fms.server.finance.api;

import org.gu.fms.domain.finance.TransferStatus;

import java.time.Instant;
import java.time.LocalDate;

public record TransferView(long id, long version, LocalDate date, long fromAccountId, String fromAccountName,
                           long toAccountId, String toAccountName, long amount, Long fee, String label,
                           String reference, TransferStatus status, String reversalReason, String userName,
                           Instant recordedAt, String currency) {
}
