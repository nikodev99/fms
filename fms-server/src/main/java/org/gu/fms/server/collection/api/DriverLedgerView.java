package org.gu.fms.server.collection.api;

import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.collection.LedgerSource;

import java.time.Instant;
import java.time.LocalDate;

/** A movement of a driver account: + increases what he owes, - decreases it. */
public record DriverLedgerView(long id, LocalDate date, Instant recordedAt, LedgerRubric rubric, long amount,
                               LedgerSource source, Long sourceId, String label, String userName) {
}
