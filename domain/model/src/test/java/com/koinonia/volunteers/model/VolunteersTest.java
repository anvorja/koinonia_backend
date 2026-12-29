package com.koinonia.volunteers.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VolunteersTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final UUID MINISTRY = UUID.randomUUID();

    @Test
    void sayingWhatIsNeeded() {
        final Opportunity published = Opportunity.publish(MINISTRY, Risk.NONE, details(" Servir  el café ", 2, TODAY),
                TODAY, NOW);
        assertThat(published.details().title()).isEqualTo("Servir el café");
        assertThat(published.details().needs()).isNull();
        assertThat(published.receives(TODAY)).isTrue();
        assertThat(published.receives(TODAY.plusDays(1))).isFalse();
        assertThatThrownBy(() -> Opportunity.publish(null, Risk.NONE, details("Café", 2, TODAY), TODAY, NOW))
                .hasMessageContaining("ministerio");
        assertThatThrownBy(() -> Opportunity.publish(MINISTRY, null, details("Café", 2, TODAY), TODAY, NOW))
                .hasMessageContaining("delicada");
        wrong(details("Ca", 2, TODAY), "Título");
        wrong(details(null, 2, TODAY), "Título");
        wrong(details("Café", 0, TODAY), "Cupos");
        wrong(details("Café", 101, TODAY), "Cupos");
        wrong(details("Café", 2, null), "Último día");
        wrong(details("Café", 2, TODAY.minusDays(1)), "Último día");
        wrong(details("Café", 2, TODAY.plusYears(1).plusDays(1)), "Último día");
        wrong(new Opportunity.Details("Café", "Preparar el café", "x".repeat(301), "Domingos", "Sede", 2, TODAY, null),
                "Qué se necesita");
        wrong(new Opportunity.Details("Café", "Preparar el café", null, "Domingos", "Sede", 2, TODAY, "http://x.test"),
                "WhatsApp");
    }

    @Test
    void itChangesUntilItEnds() {
        final Opportunity open = Opportunity.publish(MINISTRY, Risk.MONEY, details("Ofrendas", 3, TODAY), TODAY, NOW);
        final Opportunity edited = open.edit(details("Contar ofrendas", 2, TODAY), 2, TODAY, NOW);
        assertThat(edited.version()).isEqualTo(2);
        assertThat(edited.risk()).isEqualTo(Risk.MONEY);
        assertThatThrownBy(() -> open.edit(details("Contar", 2, TODAY), 3, TODAY, NOW)).hasMessageContaining("3");
        final Opportunity closed = edited.close(NOW);
        assertThat(closed.status()).isEqualTo(Opportunity.Status.CLOSED);
        assertThat(closed.receives(TODAY)).isFalse();
        assertThatThrownBy(() -> closed.close(NOW)).isInstanceOf(VolunteerException.class);
        assertThatThrownBy(() -> closed.edit(details("Contar", 2, TODAY), 0, TODAY, NOW))
                .isInstanceOf(VolunteerException.class);
        assertThatThrownBy(() -> open.cancel(" ", NOW)).hasMessageContaining("Motivo");
        assertThat(open.cancel("Ya no hace falta", NOW).endedWhy()).isEqualTo("Ya no hace falta");
    }

    @Test
    void anOfferIsAnsweredOnce() {
        final Candidacy asked = Candidacy.offer(MINISTRY, UUID.randomUUID(), " ", NOW);
        assertThat(asked.message()).isNull();
        assertThat(asked.blocksAsking(NOW)).isTrue();
        assertThatThrownBy(() -> asked.dismiss(NOW)).isInstanceOf(VolunteerException.class);
        final Candidacy assigned = asked.answer(true, NOW);
        assertThat(assigned.isAssigned()).isTrue();
        assertThatThrownBy(() -> assigned.answer(false, NOW)).isInstanceOf(VolunteerException.class);
        final Candidacy dismissed = assigned.dismiss(NOW);
        assertThat(dismissed.blocksAsking(NOW.plus(Duration.ofDays(29)))).isTrue();
        assertThat(dismissed.blocksAsking(NOW.plus(Candidacy.WAIT))).isFalse();
        assertThat(asked.answer(false, NOW).status()).isEqualTo(Candidacy.Status.DECLINED);
    }

    @Test
    void aClearanceIsForAWhileAndNeverForOneself() {
        final UUID person = UUID.randomUUID();
        final UUID pastor = UUID.randomUUID();
        final String basis = "Entrevista y referencias";
        final Clearance given = Clearance.give(person, Risk.MINORS, basis, TODAY, pastor, TODAY, NOW);
        assertThat(given.isCurrent(TODAY)).isTrue();
        assertThat(given.isCurrent(TODAY.plusDays(1))).isFalse();
        assertThatThrownBy(() -> Clearance.give(pastor, Risk.MINORS, basis, TODAY, pastor, TODAY, NOW))
                .hasMessageContaining("sí mismo");
        assertThatThrownBy(() -> Clearance.give(person, Risk.NONE, basis, TODAY, pastor, TODAY, NOW))
                .hasMessageContaining("Elige");
        assertThatThrownBy(() -> Clearance.give(person, null, basis, TODAY, pastor, TODAY, NOW))
                .hasMessageContaining("Elige");
        assertThatThrownBy(() -> Clearance.give(person, Risk.MINORS, "ok", TODAY, pastor, TODAY, NOW))
                .hasMessageContaining("Qué revisaste");
        for (final LocalDate wrong : new LocalDate[] {null, TODAY.minusDays(1), TODAY.plusYears(3)}) {
            assertThatThrownBy(() -> Clearance.give(person, Risk.MINORS, basis, wrong, pastor, TODAY, NOW))
                    .hasMessageContaining("Último día");
        }
    }

    @Test
    void everyRefusalTellsTheReaderWhatToDo() {
        assertThat(List.of(VolunteerException.notFound(), VolunteerException.changed(),
                VolunteerException.notReady("Activa «Guardar mis datos»."), VolunteerException.onlyCommunity(),
                VolunteerException.personNotFound(), VolunteerException.full(), VolunteerException.over(),
                VolunteerException.askLater(), VolunteerException.notCleared(), VolunteerException.ownClearance(),
                VolunteerException.tooMany())).allMatch(each -> each.getMessage().endsWith("."))
                .extracting(VolunteerException::getCode).doesNotHaveDuplicates();
    }

    private static void wrong(Opportunity.Details details, String message) {
        assertThatThrownBy(() -> Opportunity.publish(MINISTRY, Risk.NONE, details, TODAY, NOW))
                .isInstanceOf(VolunteerException.class).hasMessageContaining(message);
    }

    private static Opportunity.Details details(String title, int capacity, LocalDate until) {
        return new Opportunity.Details(title, "Preparar y servir", " ", "Domingos a las 9", "Sede", capacity, until,
                null);
    }
}
