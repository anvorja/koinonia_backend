package com.koinonia.people.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What the church knows about a person, for its own administration. Nothing that can be calculated is here: see
 * {@link Figures}.
 *
 * @param address    where the person lives, only for those who visit them; the community never gets it
 * @param baptizedOn may be unknown even when the baptism is confirmed
 */
public record RecordFacts(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                          LocalDate memberSince, Baptism baptism, LocalDate baptizedOn, String email,
                          String neighborhood, String occupation, String campus, String address) {
    public static final int NAME_MAX = 120;
    private static final int NAME_MIN = 3;
    private static final int EMAIL_MAX = 160;
    private static final int TEXT_MAX = 80;
    public static final int ADDRESS_MAX = 160;
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+");

    /** Checks and cleans a new state of the facts. */
    public RecordFacts validate(LocalDate today) {
        Age.requirePossible(birthDate, today);
        if (membership == null) {
            throw PeopleException.invalid("Elige la relación con la iglesia.");
        }
        for (final LocalDate date : Arrays.asList(attendingSince, memberSince, baptizedOn)) {
            if (date != null && (date.isAfter(today) || birthDate != null && date.isBefore(birthDate))) {
                throw PeopleException.invalid("Las fechas deben ser posteriores al nacimiento y no futuras.");
            }
        }
        if (memberSince != null && !membership.isOrWasMember()) {
            throw PeopleException.invalid("La fecha de membresía es solo para quien es o fue miembro.");
        }
        if (memberSince != null && attendingSince != null && memberSince.isBefore(attendingSince)) {
            throw PeopleException.invalid("La membresía no puede empezar antes de asistir a la iglesia.");
        }
        return new RecordFacts(Texts.required(legalName, NAME_MIN, NAME_MAX, "Nombre completo"), birthDate,
                membership, attendingSince, memberSince, checkedBaptism(), baptizedOn, checkedEmail(),
                Texts.optional(neighborhood, TEXT_MAX, "Sector o barrio"),
                Texts.optional(occupation, TEXT_MAX, "Ocupación"), Texts.optional(campus, TEXT_MAX, "Sede"),
                Texts.optional(address, ADDRESS_MAX, "Dirección"));
    }

    private Baptism checkedBaptism() {
        if (baptizedOn == null) {
            return baptism == null ? Baptism.UNVERIFIED : baptism;
        }
        if (baptism != null && baptism != Baptism.CONFIRMED) {
            throw PeopleException.invalid("La fecha de bautismo es solo para un bautismo confirmado.");
        }
        return Baptism.CONFIRMED;
    }

    private String checkedEmail() {
        final String clean = Texts.optional(email, EMAIL_MAX, "Correo");
        if (clean != null && !EMAIL.matcher(clean).matches()) {
            throw PeopleException.invalid("Revisa el correo.");
        }
        return clean == null ? null : clean.toLowerCase(Locale.ROOT);
    }

    /** The part that the person knows better than the office. */
    public RecordFacts withOwnAnswers(String newNeighborhood, String newOccupation) {
        return new RecordFacts(legalName, birthDate, membership, attendingSince, memberSince, baptism, baptizedOn,
                email, newNeighborhood, newOccupation, campus, address);
    }

    /** A date that the record already has, or that contradicts its other dates, stays as it is. */
    public RecordFacts withMissingBirthDate(LocalDate declared) {
        if (birthDate != null || declared == null || Stream.of(attendingSince, memberSince, baptizedOn)
                .anyMatch(date -> date != null && date.isBefore(declared))) {
            return this;
        }
        return new RecordFacts(legalName, declared, membership, attendingSince, memberSince, baptism, baptizedOn,
                email, neighborhood, occupation, campus, address);
    }

    /** What an empty cell leaves out is not known to be false, so it erases nothing. */
    public RecordFacts updatedWith(RecordFacts incoming) {
        final Membership relation = known(incoming.membership, membership);
        final Baptism water = incoming.baptism == Baptism.UNVERIFIED ? baptism : incoming.baptism;
        return new RecordFacts(known(incoming.legalName, legalName), known(incoming.birthDate, birthDate), relation,
                known(incoming.attendingSince, attendingSince),
                relation.isOrWasMember() ? known(incoming.memberSince, memberSince) : null, water,
                water == Baptism.CONFIRMED ? known(incoming.baptizedOn, baptizedOn) : null,
                known(incoming.email, email), known(incoming.neighborhood, neighborhood),
                known(incoming.occupation, occupation), known(incoming.campus, campus),
                known(incoming.address, address));
    }

    private static <T> T known(T incoming, T current) {
        return incoming == null ? current : incoming;
    }

    /** Field by field, so a person can decide. */
    public List<Difference> differences(RecordFacts next) {
        final List<Difference> found = new ArrayList<>();
        final Object[] before = values();
        final Object[] after = next.values();
        for (final Field field : Field.values()) {
            if (!Objects.equals(before[field.ordinal()], after[field.ordinal()])) {
                found.add(new Difference(field, text(before[field.ordinal()]), text(after[field.ordinal()])));
            }
        }
        return found;
    }

    /** In the order of {@link Field}. */
    private Object[] values() {
        return new Object[] {legalName, birthDate, membership, attendingSince, memberSince, baptism, baptizedOn,
            email, neighborhood, occupation, campus, address};
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    public enum Field {
        LEGAL_NAME,
        BIRTH_DATE,
        MEMBERSHIP,
        ATTENDING_SINCE,
        MEMBER_SINCE,
        BAPTISM,
        BAPTIZED_ON,
        EMAIL,
        NEIGHBORHOOD,
        OCCUPATION,
        CAMPUS,
        ADDRESS
    }

    public record Difference(Field field, String before, String after) {
    }
}
