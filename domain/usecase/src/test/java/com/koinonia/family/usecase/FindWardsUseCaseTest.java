package com.koinonia.family.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.family.Ward;
import com.koinonia.family.model.Minor;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.gateways.MinorRepository;
import com.koinonia.people.MinorRecord;
import com.koinonia.people.MinorRecords;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FindWardsUseCaseTest {
    @Test
    void onlyThoseTheOfficeConfirmedAndAreStillMinors() {
        final LocalDate birth = LocalDate.of(2015, 3, 2);
        final Minor declared = Minor.declare(UUID.randomUUID(), TieKind.PARENT, "Sofía Mina", birth, 1,
                LocalDate.of(2026, 12, 29), Instant.EPOCH);
        final UUID known = UUID.randomUUID();
        final List<Minor> all = List.of(declared, declared.confirm(known, 1), declared.confirm(UUID.randomUUID(), 1));
        final MinorRepository minors = (MinorRepository) Proxy.newProxyInstance(
                MinorRepository.class.getClassLoader(), new Class<?>[] {MinorRepository.class},
                (self, method, given) -> all);
        final MinorRecords records = (MinorRecords) Proxy.newProxyInstance(MinorRecords.class.getClassLoader(),
                new Class<?>[] {MinorRecords.class}, (self, method, given) -> known.equals(given[0])
                        ? Optional.of(new MinorRecord(known, "Sofía Mina", birth, null, null)) : Optional.empty());

        assertThat(new FindWardsUseCase(minors, records).of(UUID.randomUUID()))
                .containsExactly(new Ward(known, "Sofía"));
    }
}
