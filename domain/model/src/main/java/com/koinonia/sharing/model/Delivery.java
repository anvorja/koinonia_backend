package com.koinonia.sharing.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * What leaves the church.
 *
 * @param number      of the record that an institution signs; 0 for the rest and until it is saved
 * @param destination the public institution or what the distribution was for; {@code null} for one person,
 *                    whose name is never here
 * @param recipient   who signs for the institution; {@code null} otherwise
 * @param role        of who signs; {@code null} otherwise
 * @param done        {@code false} while it waits for the person
 */
public record Delivery(UUID id, long number, Kind kind, String destination, String recipient, String role, boolean done,
                       List<Line> lines, UUID by, Instant createdAt) {
    private static final int NAME_MAX = 120;

    public static Delivery toInstitution(String institution, String recipient, String role, List<Line> lines, UUID by,
                                         Instant now) {
        return new Delivery(UUID.randomUUID(), 0, Kind.INSTITUTION,
                Words.required(institution, NAME_MAX, "Institución"),
                Words.required(recipient, NAME_MAX, "Quién recibe"), Words.required(role, NAME_MAX, "Cargo"), true,
                lines, by, now);
    }

    /** Among many of the church, without a list of names. */
    public static Delivery within(String purpose, List<Line> lines, UUID by, Instant now) {
        return new Delivery(UUID.randomUUID(), 0, Kind.INTERNAL, Words.required(purpose, NAME_MAX, "Para qué"), null,
                null, true, lines, by, now);
    }

    public static Delivery toPerson(List<Line> lines, UUID by, Instant now) {
        return new Delivery(UUID.randomUUID(), 0, Kind.PERSON, null, null, null, false, lines, by, now);
    }

    /** It may have waited until something expired. */
    public void requireGood(boolean prescriptionSeen, LocalDate today) {
        if (lines.stream().anyMatch(each -> each.expiresOn() != null && each.expiresOn().isBefore(today))) {
            throw SharingException.expired();
        }
        if (needsPrescription() && !prescriptionSeen) {
            throw SharingException.prescriptionNeeded();
        }
    }

    public boolean needsPrescription() {
        return lines.stream().anyMatch(Line::prescription);
    }

    public boolean hasMedicines() {
        return lines.stream().anyMatch(each -> each.supply().isMedicine());
    }

    public String describe() {
        return lines.stream().map(each -> each.supply().describe(each.quantity())).collect(Collectors.joining("; "));
    }

    @Override
    public String toString() {
        return "Delivery[" + id + "]";
    }

    public enum Kind {
        INSTITUTION,
        INTERNAL,
        PERSON
    }

    /** What it was that day, even if the lot is no longer there. */
    public record Line(UUID lotId, Supply supply, int quantity, LocalDate expiresOn, boolean prescription) {
        public static Line of(Lot lot, int quantity) {
            return new Line(lot.id(), lot.supply(), quantity, lot.expiresOn(), lot.prescription());
        }
    }
}
