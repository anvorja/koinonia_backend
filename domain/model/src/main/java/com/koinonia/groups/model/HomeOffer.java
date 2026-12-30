package com.koinonia.groups.model;

import com.koinonia.groups.Rhythm;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Someone lets the church meet in their home. Offering it is up to them, and a pastor reads it before anybody counts
 * on it. The address is not here: they write it when they accept a group.
 *
 * @param paused for a while, without saying why
 * @param note   why the pastor did not approve it, for who offers it; {@code null} otherwise
 */
public record HomeOffer(UUID id, UUID accountId, Terms terms, Status status, boolean paused, String note,
                        Instant createdAt, Instant changedAt, int version) {
    private static final int CAPACITY_MIN = 2;
    private static final int CAPACITY_MAX = 50;
    /** Minutes that a meeting takes. */
    private static final int MEETING = 90;
    private static final int NOTE_MIN = 5;
    private static final int NOTE_MAX = 300;

    /** @param othersAgree the other adults who live there, if any, said yes */
    public static HomeOffer of(UUID accountId, Terms terms, boolean othersAgree, LocalDate today, Instant now) {
        requireAgreement(othersAgree);
        return new HomeOffer(UUID.randomUUID(), accountId, terms.checked(today), Status.WAITING, false, null, now,
                now, 1);
    }

    /** The pastor reads it again only when the home is not as it was: their time is theirs to change. */
    public HomeOffer change(Terms given, boolean othersAgree, int seen, LocalDate today, Instant now) {
        requireSeen(seen);
        requireAgreement(othersAgree);
        final Terms next = given.checked(today);
        final Status after = status == Status.APPROVED && next.isSameHome(terms) ? status : Status.WAITING;
        return new HomeOffer(id, accountId, next, after, paused, null, createdAt, now, version + 1);
    }

    public HomeOffer pause(boolean stop, int seen, Instant now) {
        requireSeen(seen);
        if (paused == stop) {
            throw GroupException.offerChanged();
        }
        return new HomeOffer(id, accountId, terms, status, stop, note, createdAt, now, version + 1);
    }

    public HomeOffer approve(int seen, Instant now) {
        requireSeen(seen);
        if (status != Status.WAITING) {
            throw GroupException.offerChanged();
        }
        return new HomeOffer(id, accountId, terms, Status.APPROVED, paused, null, createdAt, now, version + 1);
    }

    /** Also takes back an approval. */
    public HomeOffer giveBack(String why, int seen, Instant now) {
        requireSeen(seen);
        if (status == Status.RETURNED) {
            throw GroupException.offerChanged();
        }
        final String clean = why == null ? "" : why.strip();
        if (clean.length() < NOTE_MIN || clean.length() > NOTE_MAX) {
            throw GroupException.invalid("Motivo: escribe entre " + NOTE_MIN + " y " + NOTE_MAX + " caracteres.");
        }
        return new HomeOffer(id, accountId, terms, Status.RETURNED, paused, clean, createdAt, now, version + 1);
    }

    private void requireSeen(int seen) {
        if (seen != version) {
            throw GroupException.offerChanged();
        }
    }

    private static void requireAgreement(boolean othersAgree) {
        if (!othersAgree) {
            throw GroupException.invalid("Confirma que los demás adultos de tu casa están de acuerdo.");
        }
    }

    public enum Status {
        WAITING,
        APPROVED,
        RETURNED
    }

    public enum Availability {
        ALWAYS,
        SOMETIMES,
        /** Only between two days. */
        DATES,
        /** Someone talks with them before suggesting anything. */
        ASK_FIRST
    }

    /** How people get in. */
    public enum Access {
        NO_STAIRS,
        ELEVATOR,
        STAIRS
    }

    /**
     * What they can and cannot. Whoever plans a meeting respects all of it.
     *
     * @param restWeek never two weeks in a row
     * @param firstDay only with {@link Availability#DATES}, like {@code lastDay}
     */
    public record Terms(Availability availability, int capacity, Set<DayOfWeek> days, LocalTime from,
                        LocalTime until, Rhythm frequency, boolean restWeek, boolean children, boolean parking,
                        Access access, LocalDate firstDay, LocalDate lastDay) {
        Terms checked(LocalDate today) {
            if (availability == null || frequency == null || access == null) {
                throw GroupException.invalid("Elige cuándo puedes, cada cuánto y cómo se entra a tu casa.");
            }
            if (capacity < CAPACITY_MIN || capacity > CAPACITY_MAX) {
                throw GroupException.invalid("Personas: escribe un número entre " + CAPACITY_MIN + " y "
                        + CAPACITY_MAX + ".");
            }
            if (days == null || days.isEmpty()) {
                throw GroupException.invalid("Elige al menos un día de la semana.");
            }
            if (from == null || until == null || !from.isBefore(until)) {
                throw GroupException.invalid("Revisa el horario: la hora final va después de la inicial.");
            }
            final boolean dated = availability == Availability.DATES;
            if (dated && (firstDay == null || lastDay == null || lastDay.isBefore(firstDay)
                    || lastDay.isBefore(today) || lastDay.isAfter(today.plusYears(1)))) {
                throw GroupException.invalid("Revisa las fechas: elige desde y hasta cuándo, dentro del próximo año.");
            }
            return new Terms(availability, capacity, EnumSet.copyOf(days), from, until, frequency,
                    restWeek, children, parking, access, dated ? firstDay : null, dated ? lastDay : null);
        }

        /**
         * Whether a group that goes on may meet here. Whoever only offers some dates does not host one.
         *
         * @param already how often the groups that meet here do it
         * @param busy    days of the week when somebody already comes
         */
        public boolean fits(DayOfWeek day, LocalTime time, Rhythm rhythm, List<Rhythm> already,
                            Set<DayOfWeek> busy) {
            return availability != Availability.DATES && days.contains(day) && !busy.contains(day)
                    && !time.isBefore(from) && !time.isAfter(until.minusMinutes(MEETING))
                    && until.toSecondOfDay() - from.toSecondOfDay() >= MEETING * 60
                    && frequency.allows(rhythm, restWeek, already);
        }

        /** What a pastor looks at. */
        private boolean isSameHome(Terms other) {
            return capacity == other.capacity && children == other.children && access == other.access;
        }
    }
}
