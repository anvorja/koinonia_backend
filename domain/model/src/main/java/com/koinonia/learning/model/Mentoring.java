package com.koinonia.learning.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Two adults agree on a topic and for how long. When it is for a minor, the adult is the one who represents them: the
 * mentor never gets a way to talk with the minor.
 *
 * @param accountId   who asked
 * @param minorId     the minor it is for; {@code null} when it is for who asked
 * @param mentorPhone the mentor lets the other one see their phone while it lasts
 * @param askerPhone  the same, from who asked
 * @param endsOn      last day; {@code null} until both agree
 */
public record Mentoring(UUID id, UUID mentorId, UUID accountId, UUID minorId, String topic, int weeks, Status status,
                        boolean mentorPhone, boolean askerPhone, Instant createdAt, LocalDate endsOn,
                        Instant closedAt, int version) {
    /** Without an answer it closes by itself. */
    public static final Duration WAITS = Duration.ofDays(30);
    public static final int MAX_ASKED = 3;
    private static final int TOPIC_MIN = 5;
    private static final int TOPIC_MAX = 300;
    private static final int WEEKS_MAX = 26;

    public static Mentoring ask(UUID mentor, UUID asker, UUID minor, Terms terms, boolean phone, Instant now) {
        if (mentor.equals(asker)) {
            throw LearningException.invalid("No puedes pedirte mentoría a ti.");
        }
        final Terms clean = terms.validate();
        return new Mentoring(UUID.randomUUID(), mentor, asker, minor, clean.topic(), clean.weeks(), Status.ASKED,
                false, phone, now, null, null, 1);
    }

    /** The mentor says yes as it was asked, or proposes something else and the other one decides. */
    public Mentoring answer(UUID by, Terms terms, boolean phone, int seen, LocalDate today) {
        require(by, seen);
        final Terms clean = terms.validate();
        final boolean same = clean.topic().equals(topic) && clean.weeks() == weeks;
        if (status == Status.ASKED && by.equals(mentorId)) {
            return new Mentoring(id, mentorId, accountId, minorId, clean.topic(), clean.weeks(),
                    same ? Status.ACTIVE : Status.PROPOSED, phone, askerPhone, createdAt,
                    same ? today.plusWeeks(weeks) : null, null, version + 1);
        }
        if (status == Status.PROPOSED && by.equals(accountId) && same) {
            return new Mentoring(id, mentorId, accountId, minorId, topic, weeks, Status.ACTIVE, mentorPhone, phone,
                    createdAt, today.plusWeeks(weeks), null, version + 1);
        }
        throw LearningException.changed();
    }

    /** Any of the two, at any moment and without saying why. */
    public Mentoring close(UUID by, int seen, Instant now) {
        require(by, seen);
        return end(now);
    }

    /** The office stops it, or its time is over. */
    public Mentoring end(Instant now) {
        if (!isOpen()) {
            throw LearningException.changed();
        }
        return new Mentoring(id, mentorId, accountId, minorId, topic, weeks,
                status == Status.ACTIVE ? Status.ENDED : Status.DECLINED, false, false, createdAt, endsOn, now,
                version + 1);
    }

    public boolean isOpen() {
        return status != Status.ENDED && status != Status.DECLINED;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public boolean isOver(LocalDate today, Instant now) {
        return isOpen() && (isActive() ? endsOn.isBefore(today) : createdAt.plus(WAITS).isBefore(now));
    }

    public boolean isOf(UUID person) {
        return person.equals(mentorId) || person.equals(accountId);
    }

    public UUID other(UUID person) {
        return person.equals(mentorId) ? accountId : mentorId;
    }

    /** Whether the other person lets this one see their phone. */
    public boolean showsPhoneTo(UUID person) {
        return isActive() && (person.equals(mentorId) ? askerPhone : mentorPhone);
    }

    private void require(UUID by, int seen) {
        if (!isOf(by)) {
            throw LearningException.notFound();
        }
        if (seen != version || !isOpen()) {
            throw LearningException.changed();
        }
    }

    public enum Status {
        ASKED,
        /** The mentor proposed another topic or another time. */
        PROPOSED,
        ACTIVE,
        DECLINED,
        ENDED
    }

    public record Terms(String topic, int weeks) {
        Terms validate() {
            if (weeks < 1 || weeks > WEEKS_MAX) {
                throw LearningException.invalid("Escribe entre 1 y " + WEEKS_MAX + " semanas.");
            }
            return new Terms(Texts.required(topic, TOPIC_MIN, TOPIC_MAX, "Tema"), weeks);
        }
    }
}
