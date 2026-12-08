package org.gu.fms.server.platform.crud;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Values put in message arguments (field errors, alerts) the way the desktop shows them: the web inserts the argument
 * as it comes, so a date argument is already a French date.
 */
public final class DisplayFormats {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DisplayFormats() {
    }

    public static String date(LocalDate date) {
        return date == null ? "" : DATE.format(date);
    }
}
