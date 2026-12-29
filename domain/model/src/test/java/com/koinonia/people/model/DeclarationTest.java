package com.koinonia.people.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeclarationTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final LocalDate ADULT = LocalDate.of(1990, 5, 14);

    @Test
    void correctingOneThatWaitsKeepsItsPlace() {
        final Declaration first = send(ADULT, null, NOW);
        final Declaration second = send(ADULT, first, NOW.plus(Duration.ofHours(1)));
        assertThat(second.sentAt()).isEqualTo(NOW);
        assertThat(second.version()).isEqualTo(2);
        assertThatThrownBy(() -> second.requireOpen(1)).isInstanceOf(PeopleException.class);
        final Declaration rejected = second.requireOpen(2).reject("No encontramos ese nombre");
        assertThat(rejected.answer()).contains("nombre");
        assertThatThrownBy(() -> rejected.requireOpen(2)).isInstanceOf(PeopleException.class);
        assertThat(send(ADULT, rejected, NOW.plus(Duration.ofHours(2))).sentAt()).isAfter(NOW);
        assertThatThrownBy(() -> second.reject(" ")).isInstanceOf(PeopleException.class);
    }

    @Test
    void onlyAdultsWithTheirBirthDate() {
        assertThatThrownBy(() -> send(null, null, NOW)).isInstanceOf(PeopleException.class);
        assertThatThrownBy(() -> send(LocalDate.of(2015, 1, 1), null, NOW)).isInstanceOf(PeopleException.class);
    }

    @Test
    void theOfficeChecksEachDeclaredFact() {
        final Declaration declaration = send(ADULT, null, NOW);
        final Set<RecordFacts.Field> checked = EnumSet.allOf(RecordFacts.Field.class);
        declaration.requireChecked(declaration.facts(), checked);
        for (final RecordFacts.Field missing : EnumSet.of(RecordFacts.Field.LEGAL_NAME, RecordFacts.Field.BIRTH_DATE,
                RecordFacts.Field.ATTENDING_SINCE, RecordFacts.Field.BAPTISM)) {
            final Set<RecordFacts.Field> almost = EnumSet.allOf(RecordFacts.Field.class);
            almost.remove(missing);
            assertThatThrownBy(() -> declaration.requireChecked(declaration.facts(), almost))
                    .isInstanceOf(PeopleException.class);
        }
    }

    private static Declaration send(LocalDate birthDate, Declaration previous, Instant now) {
        return Declaration.send(UUID.randomUUID(), new RecordFacts("Rosa Inventada", birthDate, Membership.RECOGNIZED,
                LocalDate.of(2020, 1, 1), null, Baptism.CONFIRMED, null, null, null, null, null, null),
                "3001234567", "Me conoce el pastor", previous, TODAY, now);
    }
}
