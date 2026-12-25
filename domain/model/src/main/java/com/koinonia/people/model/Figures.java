package com.koinonia.people.model;

import java.time.LocalDate;

/**
 * Calculated each time from the dates and never stored, because they become false by themselves.
 *
 * @param yearsAttending null for someone who no longer attends or whose date is unknown
 */
public record Figures(Integer age, AgeGroup ageGroup, LocalDate nextBirthday, Integer yearsAttending,
                      Integer yearsAsMember) {

    public static Figures of(RecordFacts facts, LocalDate today) {
        final LocalDate birth = facts.birthDate();
        final Integer age = birth == null ? null : Age.years(birth, today);
        final boolean active = facts.membership() != Membership.INACTIVE;
        return new Figures(age, age == null ? null : AgeGroup.of(age), birth == null ? null : next(birth, today),
                active ? years(facts.attendingSince(), today) : null,
                facts.membership() == Membership.MEMBER ? years(facts.memberSince(), today) : null);
    }

    private static Integer years(LocalDate since, LocalDate today) {
        return since == null ? null : Age.years(since, today);
    }

    /** Today counts. */
    private static LocalDate next(LocalDate birth, LocalDate today) {
        final LocalDate thisYear = birth.plusYears((long) today.getYear() - birth.getYear());
        return thisYear.isBefore(today) ? birth.plusYears(today.getYear() + 1L - birth.getYear()) : thisYear;
    }

    public enum AgeGroup {
        CHILD(0),
        TEENAGER(12),
        YOUNG(18),
        ADULT(29),
        SENIOR(60);

        private final int from;

        AgeGroup(int from) {
            this.from = from;
        }

        static AgeGroup of(int age) {
            AgeGroup found = CHILD;
            for (final AgeGroup group : values()) {
                if (age >= group.from) {
                    found = group;
                }
            }
            return found;
        }
    }
}
