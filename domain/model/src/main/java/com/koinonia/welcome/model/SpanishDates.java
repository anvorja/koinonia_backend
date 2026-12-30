package com.koinonia.welcome.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/** Dates and hours as people say them here. */
final class SpanishDates {
    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter ONE = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", COLOMBIA);
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", COLOMBIA);
    private static final DateTimeFormatter IN_YEAR = DateTimeFormatter.ofPattern("d 'de' MMMM", COLOMBIA);
    private static final int NOON = 12;

    private SpanishDates() {
    }

    static String days(LocalDate from, LocalDate to) {
        if (from.equals(to)) {
            return "el " + ONE.format(from);
        }
        final String start;
        if (from.getYear() != to.getYear()) {
            start = FULL.format(from);
        } else if (from.getMonth() == to.getMonth()) {
            start = String.valueOf(from.getDayOfMonth());
        } else {
            start = IN_YEAR.format(from);
        }
        return "del " + start + " al " + FULL.format(to);
    }

    static String day(DayOfWeek day) {
        final String name = day.getDisplayName(TextStyle.FULL, COLOMBIA);
        return name.substring(0, 1).toUpperCase(COLOMBIA) + name.substring(1);
    }

    static String hour(LocalTime time) {
        final int hour = time.getHour() % NOON == 0 ? NOON : time.getHour() % NOON;
        return "%d:%02d %s".formatted(hour, time.getMinute(), time.getHour() < NOON ? "a. m." : "p. m.");
    }
}
