package com.koinonia.talents.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Something a person can do or likes, in their own words.
 *
 * @param answer why the church could not confirm it; only for {@link ReviewStatus#REJECTED}
 */
public record Talent(UUID id, UUID accountId, TalentKind kind, TalentCategory category, String title,
                     String description, Terms terms, ReviewStatus review, String answer, int version) {
    public static final int MAX_PER_PERSON = 12;
    public static final int NOTE_MAX = 500;
    private static final int TITLE_MIN = 3;
    private static final int TITLE_MAX = 80;
    private static final int DESCRIPTION_MAX = 300;
    private static final int NOTE_MIN = 5;

    public static Talent write(UUID accountId, Draft draft) {
        final Draft clean = draft.clean();
        return new Talent(UUID.randomUUID(), accountId, clean.kind, clean.category, clean.title, clean.description,
                clean.terms, ReviewStatus.NONE, null, 1);
    }

    /** What the church checked is only what it read, so another text has to be checked again. */
    public Talent edit(Draft draft) {
        final Draft clean = draft.clean();
        final boolean same = kind == clean.kind && category == clean.category && title.equals(clean.title)
                && Objects.equals(description, clean.description);
        final boolean keeps = same || review == ReviewStatus.ASKED && canBeReviewed(clean.kind);
        return new Talent(id, accountId, clean.kind, clean.category, clean.title, clean.description, clean.terms,
                keeps ? review : ReviewStatus.NONE, keeps ? answer : null, version + 1);
    }

    public Talent askReview() {
        if (!canBeReviewed(kind)) {
            throw TalentException.invalid("Solo comprobamos profesiones y oficios.");
        }
        if (review == ReviewStatus.ASKED || review == ReviewStatus.VERIFIED) {
            throw TalentException.changed();
        }
        return reviewed(ReviewStatus.ASKED, null);
    }

    public Talent answer(boolean accepted, String note) {
        if (review != ReviewStatus.ASKED) {
            throw TalentException.changed();
        }
        return accepted ? reviewed(ReviewStatus.VERIFIED, null) : reviewed(ReviewStatus.REJECTED, note);
    }

    /** What document was seen, or why it was not enough. */
    public static String note(String text) {
        return Texts.required(text, NOTE_MIN, NOTE_MAX, "Nota");
    }

    private Talent reviewed(ReviewStatus status, String note) {
        return new Talent(id, accountId, kind, category, title, description, terms, status, note, version + 1);
    }

    private static boolean canBeReviewed(TalentKind kind) {
        return kind == TalentKind.PROFESSION || kind == TalentKind.TRADE;
    }

    /** What the person writes. */
    public record Draft(TalentKind kind, TalentCategory category, String title, String description, Terms terms) {
        private Draft clean() {
            if (kind == null || category == null) {
                throw TalentException.invalid("Elige qué es y de qué área.");
            }
            return new Draft(kind, category, Texts.required(title, TITLE_MIN, TITLE_MAX, "Nombre"),
                    Texts.optional(description, DESCRIPTION_MAX, "Descripción"),
                    terms == null ? Terms.NOT_OFFERED : terms);
        }
    }
}
