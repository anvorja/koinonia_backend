package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class FindHomeAddressUseCaseTest {
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID RECORD = UUID.randomUUID();
    private static final LocalDate ADULT = LocalDate.of(1950, 1, 1);

    private final Set<Purpose> granted = EnumSet.noneOf(Purpose.class);
    private OfficialRecord official;
    private PersonalData own;
    private String displayName = "Rosa";
    private final FindHomeAddressUseCase addresses = new FindHomeAddressUseCase(
            fake(People.class, given -> List.of(new Identity(ACCOUNT, displayName, "CODE"))),
            fake(Consents.class, given -> granted), fake(PersonalDataRepository.class,
                    given -> Optional.ofNullable(own)),
            fake(OfficialRecordRepository.class, given -> Optional.ofNullable(official)),
            Clock.fixed(Instant.parse("2026-12-29T15:00:00Z"), ZoneOffset.UTC));

    @Test
    void whatThePersonWroteCountsMore() {
        official = record(ACCOUNT, ADULT);
        assertThat(find(null, RECORD).address()).isEqualTo("Calle de la ficha");
        own = new PersonalData("+573001234567", null, null, ADULT, "Calle nueva");
        final Resident rosa = find(ACCOUNT, null);
        assertThat(rosa.address()).isEqualTo("Calle nueva");
        assertThat(rosa.name()).isEqualTo("Rosa Inventada");
        assertThat(rosa.recordId()).isEqualTo(RECORD);
        // Only with their permission.
        assertThat(rosa.phone()).isNull();
        granted.add(Purpose.CHURCH_CONTACT);
        assertThat(find(ACCOUNT, null).phone()).isEqualTo("+573001234567");
        assertThat(rosa).asString().doesNotContain("Calle");
    }

    @Test
    void knowsWhoIsAMinorAndWhoDoesNotUseTheApplication() {
        official = record(null, LocalDate.of(2015, 1, 1));
        assertThat(find(null, RECORD).adult()).isFalse();
        assertThat(find(null, RECORD).accountId()).isNull();
        official = null;
        assertThat(find(ACCOUNT, null).name()).isEqualTo("Rosa");
        assertThat(find(ACCOUNT, null).address()).isNull();
        assertThat(addresses.find(null, RECORD)).isEmpty();
        displayName = null;
        assertThat(addresses.find(ACCOUNT, null)).isEmpty();
    }

    private Resident find(UUID account, UUID record) {
        return addresses.find(account, record).orElseThrow();
    }

    private static OfficialRecord record(UUID account, LocalDate birthDate) {
        return new OfficialRecord(RECORD, account, null, new RecordFacts("Rosa Inventada", birthDate,
                Membership.MEMBER, null, null, Baptism.UNVERIFIED, null, null, null, null, null,
                "Calle de la ficha"), true, 1);
    }

    private static <T> T fake(Class<T> type, Function<Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, given) -> answer.apply(given)));
    }
}
