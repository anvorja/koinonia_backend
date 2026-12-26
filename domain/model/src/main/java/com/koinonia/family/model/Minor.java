package com.koinonia.family.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * An adult says that they represent someone under 18. It opens nothing until the office sees the document, and it is
 * not the same as being family: a spouse, a parent or a stepparent gets no access without it.
 *
 * @param kind      what the adult is to the minor
 * @param legalName as declared; {@code null} once confirmed, because the record of the church says it
 * @param birthDate the same
 * @param recordId  the record of the church, once confirmed
 * @param policy    version of the policy with which the adult authorized the use of the data
 * @param answer    why it was not confirmed
 */
public record Minor(UUID id, UUID representative, TieKind kind, String legalName, LocalDate birthDate,
                    MinorStatus status, UUID recordId, int policy, String answer, int version, Instant createdAt) {
    public static final int MAX_PER_PERSON = 15;
    public static final int NOTE_MAX = 500;
    private static final int ADULT = 18;
    private static final int NAME_MIN = 3;
    private static final int NAME_MAX = 120;
    private static final int NOTE_MIN = 5;
    private static final Set<TieKind> REPRESENTATIVES = EnumSet.of(TieKind.PARENT, TieKind.ADOPTIVE_PARENT,
            TieKind.STEP_PARENT, TieKind.GRANDPARENT, TieKind.SIBLING, TieKind.GUARDIAN, TieKind.CAREGIVER,
            TieKind.OTHER);

    public static Minor declare(UUID representative, TieKind kind, String legalName, LocalDate birthDate, int policy,
                                LocalDate today, Instant now) {
        if (kind == null || !REPRESENTATIVES.contains(kind)) {
            throw FamilyException.invalid("Elige qué eres del menor.");
        }
        if (birthDate == null || birthDate.isAfter(today)) {
            throw FamilyException.invalid("Revisa la fecha de nacimiento.");
        }
        if (!birthDate.plusYears(ADULT).isAfter(today)) {
            throw FamilyException.invalid("Ya es mayor de edad: debe crear su propia cuenta.");
        }
        return new Minor(UUID.randomUUID(), representative, kind,
                Texts.required(legalName, NAME_MIN, NAME_MAX, "Nombre completo"), birthDate, MinorStatus.OPEN, null,
                policy, null, 1, now);
    }

    public Minor confirm(UUID record, int seen) {
        requireOpen(seen);
        return new Minor(id, representative, kind, null, null, MinorStatus.CONFIRMED, record, policy, null,
                version + 1, createdAt);
    }

    public Minor reject(String reason, int seen) {
        requireOpen(seen);
        return new Minor(id, representative, kind, legalName, birthDate, MinorStatus.REJECTED, null, policy, reason,
                version + 1, createdAt);
    }

    /** The document that was seen, or why it was not enough. */
    public static String note(String text) {
        return Texts.required(text, NOTE_MIN, NOTE_MAX, "Nota");
    }

    private void requireOpen(int seen) {
        if (status != MinorStatus.OPEN || version != seen) {
            throw FamilyException.changed();
        }
    }
}
