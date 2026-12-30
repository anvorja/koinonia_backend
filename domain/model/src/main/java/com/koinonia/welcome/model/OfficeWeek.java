package com.koinonia.welcome.model;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** When the office attends in a normal week, in order. */
public record OfficeWeek(List<OfficeHour> hours) {
    private static final int MOST_IN_A_DAY = 3;

    public OfficeWeek {
        hours = hours.stream().sorted(Comparator.comparing(OfficeHour::day,
                Comparator.nullsFirst(Comparator.naturalOrder())).thenComparing(OfficeHour::opens,
                Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
    }

    public OfficeWeek validate() {
        for (final OfficeHour each : hours) {
            if (each.day() == null || each.opens() == null || each.closes() == null
                    || !each.opens().isBefore(each.closes())) {
                throw WelcomeException.invalid("En cada día, escribe a qué hora empieza y a qué hora termina.");
            }
        }
        for (final DayOfWeek day : DayOfWeek.values()) {
            final List<OfficeHour> own = of(day);
            for (int each = 1; each < own.size(); each++) {
                if (own.get(each).opens().isBefore(own.get(each - 1).closes())) {
                    throw WelcomeException.invalid("El " + SpanishDates.day(day).toLowerCase(Locale.ROOT)
                            + " tiene horas que se cruzan.");
                }
            }
            if (own.size() > MOST_IN_A_DAY) {
                throw WelcomeException.invalid("Cada día admite máximo " + MOST_IN_A_DAY + " horarios.");
            }
        }
        return this;
    }

    private List<OfficeHour> of(DayOfWeek day) {
        return hours.stream().filter(each -> each.day() == day).toList();
    }

    /** Days in a row with the same hours are said together. */
    public List<Line> lines() {
        final List<Line> lines = new ArrayList<>();
        DayOfWeek first = null;
        for (final DayOfWeek day : DayOfWeek.values()) {
            final String time = time(day);
            if (first == null || !time.equals(time(first))) {
                first = day;
            }
            final boolean last = day == DayOfWeek.SUNDAY || !time.equals(time(day.plus(1)));
            if (last && !time.isEmpty()) {
                lines.add(new Line(days(first, day), time));
            }
        }
        return List.copyOf(lines);
    }

    private String time(DayOfWeek day) {
        return of(day).stream().map(each -> SpanishDates.hour(each.opens()) + " a " + SpanishDates.hour(each.closes()))
                .collect(Collectors.joining(" y "));
    }

    private static String days(DayOfWeek first, DayOfWeek last) {
        if (first == last) {
            return SpanishDates.day(first);
        }
        return SpanishDates.day(first) + (last == first.plus(1) ? " y " : " a ")
                + SpanishDates.day(last).toLowerCase(Locale.ROOT);
    }

    /** @param days one or several in a row */
    public record Line(String days, String time) {
    }
}
