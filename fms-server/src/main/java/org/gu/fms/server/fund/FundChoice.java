package org.gu.fms.server.fund;

import java.util.function.Supplier;

/**
 * The fund chosen by the user for the outflows posted inside {@link #with} (current thread only): a fund id, or the
 * owner's fund ({@link #OWNER}). Without a choice, the default applies (salaries, the loan of an instalment, the fund
 * of the category).
 */
public final class FundChoice {

    /** The owner's fund (not a row). */
    public static final long OWNER = 0L;

    private static final ThreadLocal<Long> CHOICE = new ThreadLocal<>();

    private FundChoice() {
    }

    /** Runs {@code action} with the choice; null = the default. */
    public static <T> T with(Long fundId, Supplier<T> action) {
        Long previous = CHOICE.get();
        CHOICE.set(fundId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CHOICE.remove();
            } else {
                CHOICE.set(previous);
            }
        }
    }

    /** The current choice, null = the default. */
    static Long current() {
        return CHOICE.get();
    }
}
