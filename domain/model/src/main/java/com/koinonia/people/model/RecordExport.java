package com.koinonia.people.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Evidence of a list of people that left the application: who took it, what for, and who was in it. The file is not
 * kept.
 *
 * @param people  the records in the list
 * @param leftOut how many were asked for and are not in it, because they are not known to be adults
 */
public record RecordExport(UUID id, String reason, Set<Membership> memberships, Set<Field> fields,
                           List<UUID> people, int leftOut, UUID exportedBy, Instant exportedAt) {
    private static final int REASON_MIN = 10;
    private static final int REASON_MAX = 300;
    private static final String NAME = "Nombre";

    /** @param found everyone with those memberships */
    public static RecordExport of(String reason, Collection<Membership> memberships, Collection<Field> fields,
                                  List<OfficialRecord> adults, int leftOut, UUID exportedBy, Instant now) {
        final String why = checkReason(reason);
        if (memberships.isEmpty()) {
            throw PeopleException.invalid("Elige al menos una membresía.");
        }
        if (adults.isEmpty()) {
            throw PeopleException.invalid("No hay fichas de personas que sepamos mayores de edad con esa membresía.");
        }
        final Set<Field> chosen = EnumSet.noneOf(Field.class);
        chosen.addAll(fields);
        return new RecordExport(UUID.randomUUID(), why, EnumSet.copyOf(memberships), chosen,
                adults.stream().map(OfficialRecord::id).toList(), leftOut, exportedBy, now);
    }

    public static String checkReason(String reason) {
        return Texts.required(reason, REASON_MIN, REASON_MAX, "Motivo");
    }

    public List<String> headers() {
        final List<String> headers = new ArrayList<>(List.of(NAME));
        fields.forEach(field -> headers.add(field.header));
        return headers;
    }

    /** @param mayWrite whether the person lets the church write to them; the others go without email */
    public List<String> row(OfficialRecord person, boolean mayWrite) {
        final List<String> cells = new ArrayList<>(List.of(person.facts().legalName()));
        for (final Field field : fields) {
            final Object value = field == Field.EMAIL && !mayWrite ? null : field.value.apply(person.facts());
            cells.add(value == null ? "" : value.toString());
        }
        return cells;
    }

    /** All that may leave. The birth date and the address are not here on purpose. */
    public enum Field {
        MEMBERSHIP("Membresía", facts -> label(facts.membership())),
        ATTENDING_SINCE("Asiste desde", RecordFacts::attendingSince),
        MEMBER_SINCE("Miembro desde", RecordFacts::memberSince),
        BAPTISM("Bautismo", facts -> label(facts.baptism())),
        EMAIL("Correo", RecordFacts::email),
        NEIGHBORHOOD("Barrio", RecordFacts::neighborhood),
        OCCUPATION("Ocupación", RecordFacts::occupation),
        CAMPUS("Sede", RecordFacts::campus);

        private final String header;
        private final Function<RecordFacts, Object> value;

        Field(String header, Function<RecordFacts, Object> value) {
            this.header = header;
            this.value = value;
        }
    }

    private static String label(Membership membership) {
        return switch (membership) {
            case NEWCOMER -> "Nuevo congregante";
            case RECOGNIZED -> "Congregante";
            case MEMBER -> "Miembro";
            case INACTIVE -> "Inactivo";
        };
    }

    private static String label(Baptism baptism) {
        return switch (baptism) {
            case CONFIRMED -> "Confirmado";
            case NOT_BAPTIZED -> "No se ha bautizado";
            case UNVERIFIED -> "Sin verificar";
        };
    }
}
