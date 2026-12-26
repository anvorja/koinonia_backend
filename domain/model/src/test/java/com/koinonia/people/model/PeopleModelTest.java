package com.koinonia.people.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.people.model.CommunityProfile.Visibility;
import com.koinonia.privacy.Purpose;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PeopleModelTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final LocalDate ADULT = LocalDate.of(1990, 5, 14);
    private static final LocalDate CHILD = LocalDate.of(2008, 12, 26);
    private static final Set<Purpose> ALL = EnumSet.allOf(Purpose.class);

    @ParameterizedTest
    @CsvSource({"300 123 4567,+573001234567", "(601) 234-5678,+576012345678", "+34 600 111 222,+34600111222"})
    void aPhoneIsKeptWithItsCountry(String written, String kept) {
        assertThat(write(written, ADULT).phone()).isEqualTo(kept);
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "abc", "5001234567", "+0123456789", "+1234567890123456"})
    void aPhoneThatCannotBeDialedIsRejected(String written) {
        assertThatThrownBy(() -> write(written, ADULT)).isInstanceOf(PeopleException.class);
    }

    @Test
    void emptyDataIsAbsentDataAndLongTextIsRejected() {
        final PersonalData empty = PersonalData.write(" ", null, "  ", null, null, TODAY);
        assertThat(empty).isEqualTo(new PersonalData(null, null, null, null, null));
        assertThat(PersonalData.write(null, " La  Floresta ", null, null, null, TODAY).neighborhood())
                .isEqualTo("La Floresta");
        assertThatThrownBy(() -> PersonalData.write(null, "a".repeat(81), null, null, null, TODAY))
                .hasMessageContaining("80");
    }

    @Test
    void someoneUnder18DoesNotWriteTheirOwnData() {
        assertThatThrownBy(() -> write(null, CHILD)).extracting("code").isEqualTo("UNDERAGE");
        assertThat(write(null, CHILD.minusDays(1)).birthDate()).isEqualTo("2008-12-25");
        assertThatThrownBy(() -> write(null, TODAY.plusDays(1))).hasMessageContaining("nacimiento");
        assertThatThrownBy(() -> write(null, LocalDate.of(1900, 1, 1))).hasMessageContaining("nacimiento");
    }

    @Test
    void onlyAConsentingVerifiedAdultIsVisible() {
        final PersonalData own = write("3001234567", ADULT);
        assertThat(visibility(true, ALL, own, null)).isEqualTo(Visibility.VISIBLE);
        assertThat(visibility(false, ALL, own, null)).isEqualTo(Visibility.NOT_VERIFIED);
        assertThat(visibility(true, Set.of(Purpose.PERSONAL_DATA), own, null)).isEqualTo(Visibility.HIDDEN);
        assertThat(visibility(true, ALL, null, null)).isEqualTo(Visibility.BIRTH_DATE_MISSING);
        assertThat(visibility(true, ALL, own, record(null, Membership.MEMBER, null))).isEqualTo(Visibility.VISIBLE);
    }

    @Test
    void theBirthDateThatTheChurchConfirmedCountsMore() {
        assertThat(visibility(true, ALL, write(null, ADULT), record(CHILD, Membership.MEMBER, null)))
                .isEqualTo(Visibility.UNDERAGE);
    }

    @Test
    void eachPieceIsShownOnlyWithItsOwnConsent() {
        final PersonalData own = PersonalData.write("3001234567", "La Floresta", "Me gusta cantar", ADULT, null, TODAY);
        final OfficialRecord official = record(ADULT, Membership.MEMBER, LocalDate.of(2019, 8, 18));
        final CommunityProfile bare = profile(Set.of(Purpose.COMMUNITY_PROFILE), own, official);
        assertThat(bare.about()).isEqualTo("Me gusta cantar");
        assertThat(bare.neighborhood()).isNull();
        assertThat(bare.member()).isFalse();
        assertThat(bare.memberSinceYear()).isNull();
        assertThat(bare.baptized()).isFalse();
        final CommunityProfile full = profile(ALL, own, official);
        assertThat(full.neighborhood()).isEqualTo("La Floresta");
        assertThat(full.memberSinceYear()).isEqualTo(2019);
        assertThat(full.baptized()).isTrue();
        assertThat(profile(ALL, null, null).member()).isFalse();
        assertThat(profile(ALL, null, record(ADULT, Membership.RECOGNIZED, null)).member()).isFalse();
        assertThat(profile(ALL, null, record(ADULT, Membership.MEMBER, null)).memberSinceYear()).isNull();
    }

    @Test
    void anOfficialRecordNeedsCoherentData() {
        assertThat(record(ADULT, Membership.MEMBER, LocalDate.of(2019, 8, 18)).facts().validate(TODAY).legalName())
                .isEqualTo("Ana Prueba");
        assertThat(record(null, Membership.INACTIVE, LocalDate.of(2019, 8, 18)).facts().validate(TODAY)).isNotNull();
        for (final OfficialRecord wrong : new OfficialRecord[] {
            record(ADULT, null, null), record(ADULT, Membership.MEMBER, TODAY.plusDays(1)),
            record(ADULT, Membership.MEMBER, ADULT.minusDays(1)),
            record(ADULT, Membership.NEWCOMER, LocalDate.of(2019, 8, 18)),
            record(ADULT, Membership.RECOGNIZED, LocalDate.of(2019, 8, 18)),
            named("A"), named(null)}) {
            assertThatThrownBy(() -> wrong.facts().validate(TODAY)).isInstanceOf(PeopleException.class);
        }
        assertThatThrownBy(() -> new RecordChange(record(ADULT, Membership.MEMBER, null), " no ",
                UUID.randomUUID(), Instant.EPOCH)).hasMessageContaining("soporte");
    }

    @Test
    void aRequestIsAnsweredOnceAndWithAReason() {
        final DataRequest open =
                DataRequest.open(UUID.randomUUID(), DataRequest.Kind.CORRECTION, "Mi fecha", Instant.EPOCH);
        assertThatThrownBy(() -> open.resolve(true, " ", Instant.EPOCH)).hasMessageContaining("Respuesta");
        assertThat(open.resolve(true, "Corregida", Instant.EPOCH).status()).isEqualTo(DataRequest.Status.ACCEPTED);
        final DataRequest rejected = open.resolve(false, "Falta el acta", Instant.EPOCH);
        assertThat(rejected.status()).isEqualTo(DataRequest.Status.REJECTED);
        assertThatThrownBy(() -> rejected.resolve(true, "Corregida", Instant.EPOCH))
                .extracting("code").isEqualTo("REQUEST_ALREADY_RESOLVED");
    }

    private static PersonalData write(String phone, LocalDate birthDate) {
        return PersonalData.write(phone, null, null, birthDate, null, TODAY);
    }

    private static Visibility visibility(boolean inCommunity, Set<Purpose> given, PersonalData own,
                                         OfficialRecord official) {
        return CommunityProfile.visibility(inCommunity, false, given, own, official, TODAY);
    }

    private static CommunityProfile profile(Set<Purpose> given, PersonalData own, OfficialRecord official) {
        return CommunityProfile.of(UUID.randomUUID(), "Ana", given, own, official);
    }

    private static OfficialRecord record(LocalDate birthDate, Membership membership, LocalDate memberSince) {
        return new OfficialRecord(null, null, null, new RecordFacts("Ana  Prueba", birthDate, membership, null,
                memberSince, memberSince == null ? null : Baptism.CONFIRMED, memberSince, null, null, null, null, null),
                false, 0);
    }

    private static OfficialRecord named(String name) {
        return new OfficialRecord(null, null, null, new RecordFacts(name, null, Membership.MEMBER, null, null,
                null, null, null, null, null, null, null), false, 0);
    }
}
