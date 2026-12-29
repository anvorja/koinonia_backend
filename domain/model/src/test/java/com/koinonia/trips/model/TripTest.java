package com.koinonia.trips.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TripTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDateTime LEAVES = LocalDateTime.of(2027, 1, 3, 9, 0);
    private static final Trip.Destination CULT = new Trip.Destination(UUID.randomUUID(), "Culto",
            Instant.parse("2027-01-03T15:00:00Z"), Instant.parse("2027-01-03T17:00:00Z"));
    private final UUID ana = UUID.randomUUID();

    @Test
    void isTidyAndForgetsWhereTheyMeetWhenItEnds() {
        final Trip trip = Trip.publish(ana, CULT, plan(LEAVES, 3, "300 123 4567", " "), NOW);
        assertThat(trip.plan().sector()).isEqualTo("Meléndez");
        assertThat(trip.plan().phone()).isEqualTo("+573001234567");
        assertThat(trip.plan().note()).isNull();
        assertThat(trip.leavesAt()).isEqualTo("2027-01-03T14:00:00Z");
        assertThat(trip.isDrivenBy(ana)).isTrue();
        assertThat(trip.receives(NOW)).isTrue();
        assertThat(trip.receives(trip.leavesAt())).isFalse();
        assertThat(trip.isOver(trip.leavesAt().plus(Duration.ofHours(6)))).isFalse();
        assertThat(trip.isOver(trip.leavesAt().plus(Duration.ofHours(7)))).isTrue();
        final Trip cancelled = trip.cancel("Se dañó el carro", NOW);
        assertThat(cancelled.plan()).isEqualTo(new Trip.Plan("Meléndez", LEAVES, 3, null, null, null, null, null));
        assertThat(cancelled.version()).isEqualTo(2);
        assertThatThrownBy(() -> cancelled.close(NOW)).isInstanceOf(TripException.class);
        assertThatThrownBy(() -> trip.cancel("x", NOW)).hasMessageContaining("Motivo");
    }

    @Test
    void leavesNearTheHourOfTheEvent() {
        for (final LocalDateTime wrong : new LocalDateTime[] {null, LEAVES.minusDays(1), LEAVES.plusHours(4),
            LocalDateTime.of(2026, 12, 29, 9, 0)}) {
            assertThatThrownBy(() -> Trip.publish(ana, CULT, plan(wrong, 3, null, null), NOW))
                    .hasMessageContaining("Hora de salida");
        }
    }

    @Test
    void eachFieldSaysWhatIsWrong() {
        assertThatThrownBy(() -> Trip.publish(ana, CULT, plan(LEAVES, 0, null, null), NOW))
                .hasMessageContaining("Cupos");
        assertThatThrownBy(() -> Trip.publish(ana, CULT, plan(LEAVES, 8, null, null), NOW))
                .hasMessageContaining("Cupos");
        assertThatThrownBy(() -> Trip.publish(ana, CULT, plan(LEAVES, 3, "12", null), NOW))
                .hasMessageContaining("Teléfono");
        assertThatThrownBy(() -> Trip.publish(ana, CULT, plan(LEAVES, 3, null, "https://malo.test"), NOW))
                .hasMessageContaining("WhatsApp");
        final Trip trip = Trip.publish(ana, CULT, plan(LEAVES, 3, null, null), NOW);
        assertThatThrownBy(() -> trip.edit(plan(LEAVES, 1, null, null), 2, NOW)).hasMessageContaining("confirmaste 2");
        assertThat(trip.edit(plan(LEAVES, 2, null, null), 2, NOW).plan().seats()).isEqualTo(2);
    }

    @Test
    void aSeatIsAnsweredOnceAndANoForgetsThePhone() {
        final UUID trip = UUID.randomUUID();
        for (final int wrong : new int[] {0, 5}) {
            assertThatThrownBy(() -> Seat.ask(trip, ana, wrong, null, null, NOW)).hasMessageContaining("Cupos");
        }
        final Seat asked = Seat.ask(trip, ana, 2, "3001234567", " Hola ", NOW);
        assertThat(asked.message()).isEqualTo("Hola");
        final Seat inside = asked.answer(true, NOW);
        assertThat(inside.isConfirmed()).isTrue();
        assertThat(inside.phone()).isEqualTo("+573001234567");
        assertThatThrownBy(() -> inside.answer(true, NOW)).isInstanceOf(TripException.class);
        assertThatThrownBy(() -> asked.dismiss(NOW)).isInstanceOf(TripException.class);
        assertThat(inside.dismiss(NOW).phone()).isNull();
        assertThat(asked.answer(false, NOW).message()).isNull();
    }

    @Test
    void everyRefusalSaysWhatToDo() {
        assertThat(List.of(TripException.notFound(), TripException.changed(), TripException.onlyCommunity(),
                TripException.notDriver(), TripException.eventNotFound(), TripException.full(), TripException.over(),
                TripException.alreadyAsked(), TripException.tooMany(), TripException.notReady("Falta algo.")))
                .allSatisfy(error -> assertThat(error.getMessage()).endsWith("."))
                .extracting(TripException::getCode).doesNotHaveDuplicates();
    }

    private static Trip.Plan plan(LocalDateTime leaves, int seats, String phone, String chat) {
        return new Trip.Plan(" Meléndez ", leaves, seats, " ", "Portería de Unicentro", "Renault gris", phone, chat);
    }
}
