package org.gu.fms.domain.fund;

/**
 * How the collections of a day are shared out among the envelopes once each driver's commission (and its charges)
 * is paid from his own collection (owner's setting, ADR SaaS-014). When the money does not cover what the day owes,
 * every mode shares it out <b>in proportion</b> to what each envelope is owed that day (vehicle items excepted: a
 * vehicle's collections pay its own loans and provisions first).
 */
public enum DistributionMode {

    /**
     * Default. Each envelope receives what it is owed for the day (the shares of the days since the last validated
     * day, the commissions and percentages of the day's collections, the km recorded since), the rest to the owner.
     * What a day does not cover is not carried: it is written off when the next day is validated.
     */
    DAY_DUES,

    /**
     * Each envelope first receives what it is owed for the day; what stays owed from earlier days (and payslip gaps)
     * is then caught up with what remains, in the order Salaries → Taxes → loans → provisions. The owner receives
     * something only when nothing is late.
     */
    DAY_DUES_THEN_LATE,

    /**
     * Model of 12/12/2026 (ADR SaaS-010): everything owed, of the day or late, is filled envelope after envelope in
     * the order Salaries → Taxes → loans → provisions; the owner receives the rest.
     */
    PRIORITY
}

