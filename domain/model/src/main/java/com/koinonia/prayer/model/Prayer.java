package com.koinonia.prayer.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Something that a person asks others to pray for. It is never counted nor compared with others.
 *
 * @param groupId   who reads it when it is for one group; {@code null} for the others
 * @param anonymous nobody is told who wrote it, not even the pastors
 * @param thanks    what the author tells afterwards; {@code null} while there is nothing
 * @param note      why it was returned, for the author
 * @param until     when the community stops seeing it; {@code null} if it was never published
 * @param flagged   someone of the community asked to review it again
 */
public record Prayer(UUID id, UUID accountId, Audience audience, UUID groupId, boolean anonymous, String text,
                     String thanks, PrayerStatus status, String note, Instant until, boolean flagged, Instant createdAt,
                     Instant changedAt, int version) {
    public static final int MAX_PER_PERSON = 20;
    public static final Duration CYCLE = Duration.ofDays(7);
    private static final int TEXT_MIN = 5;
    private static final int TEXT_MAX = 600;
    private static final int NOTE_MAX = 300;

    public static Prayer write(UUID accountId, Draft draft, Instant now) {
        final Draft clean = draft.checked();
        final PrayerStatus first = first(clean.audience(), false);
        return new Prayer(UUID.randomUUID(), accountId, clean.audience(), clean.groupId(), clean.anonymous(),
                clean.text(), clean.thanks(), first, null, end(first, now), false, now, now, 1);
    }

    private static PrayerStatus first(Audience audience, boolean questioned) {
        return switch (audience) {
            case COMMUNITY -> PrayerStatus.IN_REVIEW;
            case GROUP -> questioned ? PrayerStatus.IN_REVIEW : PrayerStatus.PUBLISHED;
            case ONLY_ME, PASTORS -> PrayerStatus.OPEN;
        };
    }

    private static Instant end(PrayerStatus status, Instant now) {
        return status == PrayerStatus.PUBLISHED ? now.plus(CYCLE) : null;
    }

    /** What changes is read again before the community sees it, or the group if someone asked to review it. */
    public Prayer edit(Draft draft, Instant now) {
        final Draft clean = draft.checked();
        final PrayerStatus next = first(clean.audience(), flagged || status == PrayerStatus.RETURNED
                || status == PrayerStatus.IN_REVIEW);
        return new Prayer(id, accountId, clean.audience(), clean.groupId(), clean.anonymous(), clean.text(),
                clean.thanks(), next, null, end(next, now), false, createdAt, now, version + 1);
    }

    /** One more week, without another review because it says the same. */
    public Prayer renew(Instant now) {
        require(status == PrayerStatus.PUBLISHED);
        return with(status, note, now.plus(CYCLE), flagged, now);
    }

    public Prayer end(Instant now) {
        require(status != PrayerStatus.ENDED);
        return with(PrayerStatus.ENDED, null, until, false, now);
    }

    /** A pastor looked at it. One that the community already sees keeps its week. */
    public Prayer publish(Instant now) {
        requireInReview();
        return with(PrayerStatus.PUBLISHED, null, status == PrayerStatus.PUBLISHED ? until : now.plus(CYCLE), false,
                now);
    }

    /** Also one that the community already reads, without anyone asking for it. */
    public Prayer giveBack(String why, Instant now) {
        require(isInReview() || audience == Audience.COMMUNITY && isShown(now));
        return with(PrayerStatus.RETURNED, clean(why, TEXT_MIN, NOTE_MAX, "Motivo"), null, false, now);
    }

    public Prayer receive(Instant now) {
        require(audience == Audience.PASTORS && status == PrayerStatus.OPEN);
        return with(PrayerStatus.RECEIVED, null, null, false, now);
    }

    public Prayer flag(Instant now) {
        require(isShown(now));
        return with(status, note, until, true, changedAt);
    }

    public boolean isShown(Instant now) {
        return status == PrayerStatus.PUBLISHED && now.isBefore(until);
    }

    /** Waits for the decision of a pastor, before or after others see it. */
    public boolean isInReview() {
        return status == PrayerStatus.IN_REVIEW || status == PrayerStatus.PUBLISHED && flagged;
    }

    private void requireInReview() {
        require(isInReview());
    }

    private static void require(boolean possible) {
        if (!possible) {
            throw PrayerException.changed();
        }
    }

    private Prayer with(PrayerStatus next, String why, Instant end, boolean asked, Instant now) {
        return new Prayer(id, accountId, audience, groupId, anonymous, text, thanks, next, why, end, asked, createdAt,
                now, version + 1);
    }

    private static String clean(String given, int min, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < min || clean.length() > max) {
            throw PrayerException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
        }
        return clean;
    }

    /** What the author writes. */
    public record Draft(Audience audience, UUID groupId, boolean anonymous, String text, String thanks) {
        Draft checked() {
            if (audience == null) {
                throw PrayerException.invalid("Elige quién puede leerla.");
            }
            if (audience == Audience.GROUP && groupId == null) {
                throw PrayerException.invalid("Elige con cuál grupo la compartes.");
            }
            return new Draft(audience, audience == Audience.GROUP ? groupId : null,
                    anonymous && audience != Audience.ONLY_ME, clean(text, TEXT_MIN, TEXT_MAX, "Petición"),
                    thanks == null || thanks.isBlank() ? null : clean(thanks, TEXT_MIN, TEXT_MAX, "Agradecimiento"));
        }
    }
}
