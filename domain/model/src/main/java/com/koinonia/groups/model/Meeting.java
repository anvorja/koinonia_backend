package com.koinonia.groups.model;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * One day that a group meets. The weekly ones are not stored until the leader changes something in them.
 *
 * @param time  {@code null} for the usual one
 * @param topic what they will talk about; {@code null} when nobody wrote it
 * @param extra on another day than the usual one
 */
public record Meeting(UUID groupId, LocalDate day, LocalTime time, String topic, boolean extra, boolean cancelled) {
    /** How far ahead a leader may plan. */
    public static final int DAYS_AHEAD = 60;
    private static final int WEEKS_SHOWN = 4;
    private static final int TOPIC_MAX = 120;

    public static Meeting plan(Group group, LocalDate day, Change change, LocalDate today) {
        if (day.isBefore(today) || day.isAfter(today.plusDays(DAYS_AHEAD))) {
            throw GroupException.invalid("Elige un día entre hoy y los próximos " + DAYS_AHEAD + ".");
        }
        final String topic = change.topic() == null || change.topic().isBlank() ? null : change.topic().strip();
        if (topic != null && topic.length() > TOPIC_MAX) {
            throw GroupException.invalid("Tema: escribe hasta " + TOPIC_MAX + " caracteres.");
        }
        final Group.Details usual = group.details();
        return new Meeting(group.id(), day, usual.time().equals(change.time()) ? null : change.time(), topic,
                !isUsual(usual, day), change.cancelled());
    }

    /** The next weekly ones and those that the leader added, in order. */
    public static List<Meeting> upcoming(Group group, List<Meeting> stored, LocalDate today) {
        final Group.Details usual = group.details();
        final List<Meeting> valid = stored.stream().filter(each -> !each.day().isBefore(today))
                .filter(each -> each.extra() || isUsual(usual, each.day())).toList();
        final Stream<Meeting> weekly = IntStream.rangeClosed(0, DAYS_AHEAD).mapToObj(today::plusDays)
                .filter(day -> isUsual(usual, day)).limit(WEEKS_SHOWN)
                .map(day -> new Meeting(group.id(), day, null, null, false, false));
        return Stream.concat(valid.stream(), weekly)
                .collect(Collectors.toMap(Meeting::day, Function.identity(), (changed, plain) -> changed)).values()
                .stream().sorted(Comparator.comparing(Meeting::day)).toList();
    }

    private static boolean isUsual(Group.Details usual, LocalDate day) {
        return day.getDayOfWeek() == usual.day() && usual.rhythm().meets(day);
    }

    public LocalTime timeOr(LocalTime usual) {
        return time == null ? usual : time;
    }

    /** What the leader decides about one day. */
    public record Change(LocalTime time, String topic, boolean cancelled) {
    }
}
