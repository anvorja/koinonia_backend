package com.koinonia.people.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * What a person says about themselves so the church can recognize them. Nothing here is official: the office checks it,
 * and then it is deleted. Each account has at most one.
 *
 * @param facts     as declared, even a baptism that says it is confirmed
 * @param reference who knows them, or anything that helps the office
 * @param version   grows each time the person sends it, so nobody answers what they did not read
 * @param answer    why it was not accepted
 */
public record Declaration(UUID accountId, RecordFacts facts, String phone, String reference, Status status,
                          int version, Instant sentAt, String answer) {
    public static final int REFERENCE_MAX = 300;
    private static final int ANSWER_MIN = 5;
    private static final int ANSWER_MAX = 300;

    /** Correcting one that is waiting keeps its place in the queue. */
    public static Declaration send(UUID accountId, RecordFacts facts, String phone, String reference,
                                   Declaration previous, LocalDate today, Instant now) {
        final RecordFacts valid = facts.validate(today);
        if (valid.birthDate() == null) {
            throw PeopleException.invalid("Escribe tu fecha de nacimiento.");
        }
        if (!Age.isAdult(valid.birthDate(), today)) {
            throw PeopleException.underage();
        }
        final boolean waiting = previous != null && previous.status == Status.OPEN;
        return new Declaration(accountId, valid, PersonalData.cleanPhone(phone),
                Texts.optional(reference, REFERENCE_MAX, "Quién te conoce"), Status.OPEN,
                previous == null ? 1 : previous.version + 1, waiting ? previous.sentAt : now, null);
    }

    /** The person always gets a reason, and can correct it and send it again. */
    public Declaration reject(String reason) {
        return new Declaration(accountId, facts, phone, reference, Status.REJECTED, version, sentAt,
                Texts.required(reason, ANSWER_MIN, ANSWER_MAX, "Motivo"));
    }

    /**
     * What was declared enters the record only after someone compared it with a document or with the church.
     *
     * @param facts     what will be kept; what is left empty or unverified needs no check
     * @param confirmed the fields that the office says it checked
     */
    public void requireChecked(RecordFacts facts, Set<RecordFacts.Field> confirmed) {
        final Set<RecordFacts.Field> needed = EnumSet.of(RecordFacts.Field.LEGAL_NAME, RecordFacts.Field.MEMBERSHIP);
        if (this.facts.birthDate() != null) {
            needed.add(RecordFacts.Field.BIRTH_DATE);
        }
        if (this.facts.attendingSince() != null && facts.attendingSince() != null) {
            needed.add(RecordFacts.Field.ATTENDING_SINCE);
        }
        if (this.facts.baptism() != Baptism.UNVERIFIED && facts.baptism() != Baptism.UNVERIFIED) {
            needed.add(RecordFacts.Field.BAPTISM);
        }
        if (!confirmed.containsAll(needed)) {
            throw PeopleException.invalid("Marca «Lo comprobé» en cada dato que declaró la persona.");
        }
    }

    public Declaration requireOpen(int seen) {
        if (status != Status.OPEN || version != seen) {
            throw PeopleException.declarationChanged();
        }
        return this;
    }

    public enum Status {
        OPEN,
        REJECTED
    }
}
