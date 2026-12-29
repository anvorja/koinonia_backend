package com.koinonia.sharing.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.koinonia.sharing.model.Kit.Part;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class KitTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final Supply RICE = Supply.of(Category.FOOD, "Arroz", null, Measure.BAG);
    private static final Supply SOAP = Supply.of(Category.HYGIENE, "Jabón", null, Measure.UNIT);
    private static final List<Part> PARTS = List.of(Part.of(RICE, 2), Part.of(SOAP, 1));

    @Test
    void whatRunsOutFirstDecidesForHowManyThereIsEnough() {
        final Kit kit = Kit.create(" Mercado ", 4, PARTS);
        final List<Lot> lots = List.of(lot(Supply.of(Category.FOOD, "ARROZ", null, Measure.BAG), 3, 90),
                lot(RICE, 2, 5), lot(SOAP, 20, null));
        final Kit.Stock stock = kit.stock(lots, TODAY);
        assertThat(kit.name()).isEqualTo("Mercado");
        assertThat(stock.complete()).isEqualTo(2);
        assertThat(stock.parts()).extracting(Kit.Have::missing).containsExactly(3, 0);
        assertThat(kit.pick(lots, 2, TODAY)).containsExactly(new Kit.Taken(lots.get(1).id(), 2),
                new Kit.Taken(lots.getFirst().id(), 2), new Kit.Taken(lots.getLast().id(), 2));
        rejected("NOT_READY", () -> kit.pick(lots, 3, TODAY));
        // Six days later, some of the rice is no longer good.
        assertThat(kit.stock(lots, TODAY.plusDays(6)).complete()).isEqualTo(1);
        rejected("NOT_READY", () -> kit.pick(List.of(), 1, TODAY));
        rejected("INVALID_SHARING", () -> kit.pick(lots, 0, TODAY));
    }

    @Test
    void whatMakesNoSenseIsNotSaved() {
        final Kit kit = Kit.create("Mercado", 1, PARTS);
        assertThat(kit.change("Otro", 1000, PARTS).version()).isEqualTo(2);
        for (final ThrowingCallable wrong : List.<ThrowingCallable>of(() -> Kit.create("ab", 1, PARTS),
                () -> Kit.create("Mercado", 0, PARTS), () -> kit.change("Mercado", 1001, PARTS),
                () -> Kit.create("Mercado", 1, null), () -> Kit.create("Mercado", 1, List.of()),
                () -> Kit.create("Mercado", 1, List.of(PARTS.getFirst(), Part.of(RICE, 5))),
                () -> Part.of(RICE, 0), () -> Part.of(RICE, 101),
                () -> Part.of(Supply.of(Category.MEDICINES, "Jarabe", null, Measure.BOTTLE), 1))) {
            rejected("INVALID_SHARING", wrong);
        }
    }

    @Test
    void whatIsMissingIsNamedInANoteThatFits() {
        final Wanted wanted = Wanted.missing(Category.FOOD, false, List.of("Arroz", "x".repeat(150), "Lentejas"), NOW);
        assertThat(wanted.note()).isEqualTo("Sobre todo: Arroz, Lentejas");
        assertThat(wanted.level()).isEqualTo(Wanted.Level.NEEDED);
        assertThat(Wanted.missing(Category.FOOD, true, List.of("Arroz"), NOW).level()).isEqualTo(Wanted.Level.URGENT);
    }

    private static Lot lot(Supply supply, int quantity, Integer days) {
        return Lot.receive(supply, quantity, days == null ? null : TODAY.plusDays(days), false, false, TODAY, NOW);
    }

    private static void rejected(String code, ThrowingCallable call) {
        assertThatExceptionOfType(SharingException.class).isThrownBy(call)
                .satisfies(problem -> assertThat(problem.getCode()).isEqualTo(code));
    }
}
