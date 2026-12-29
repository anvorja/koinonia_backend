package com.koinonia.sharing.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.DomainException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class SupplyModelTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final UUID ONE = UUID.randomUUID();
    private static final String CHANGED = "SHARING_CHANGED";
    private static final String INVALID = "INVALID_SHARING";
    private static final Supply RICE = Supply.of(Category.FOOD, " Arroz ", null, Measure.KILO);
    private static final Supply SHOES = Supply.of(Category.CLOTHES, "Zapatos", " 38 ", Measure.UNIT);
    private static final Supply SYRUP = Supply.of(Category.MEDICINES, "Jarabe", null, Measure.BOTTLE);

    @Test
    void theSameThingIsTheSameWhoeverWroteIt() {
        assertThat(RICE.describe(1)).isEqualTo("Arroz, 1 kilo");
        assertThat(SHOES.describe(2)).isEqualTo("Zapatos talla 38, 2 unidades");
        assertThat(SHOES.isSame(Supply.of(Category.CLOTHES, "zapatos", "38", Measure.UNIT))).isTrue();
        assertThat(SHOES.isSame(Supply.of(Category.CLOTHES, "zapatos", null, Measure.UNIT))).isFalse();
        assertThat(RICE.isSame(Supply.of(Category.FOOD, "Arroz", null, Measure.BAG))).isFalse();
        assertThat(RICE.isSame(Supply.of(Category.OTHER, "Arroz", null, Measure.KILO))).isFalse();
        assertThat(RICE.isSame(Supply.of(Category.FOOD, "Lentejas", null, Measure.KILO))).isFalse();
        rejected(INVALID, () -> Supply.of(Category.FOOD, "x", null, Measure.KILO));
        rejected(INVALID, () -> Supply.of(Category.FOOD, "Arroz", null, null));
        rejected(INVALID, () -> Supply.of(null, "Arroz", null, Measure.KILO));
        rejected(INVALID, () -> Supply.of(Category.CLOTHES, "Zapatos", "x".repeat(21), Measure.UNIT));
        assertThat(Category.FIRST_AID.needsDate()).isFalse();
    }

    @Test
    void theChurchSaysHowMuchItNeedsSomething() {
        final Wanted wanted = Wanted.say(Category.FOOD, Wanted.Level.URGENT, " Enlatados ", NOW);
        assertThat(wanted.note()).isEqualTo("Enlatados");
        assertThat(Wanted.say(Category.FOOD, Wanted.Level.ENOUGH, null, NOW).note()).isNull();
        assertThat(Wanted.say(Category.FOOD, Wanted.Level.ENOUGH, " ", NOW).note()).isNull();
        rejected(INVALID, () -> Wanted.say(null, Wanted.Level.ENOUGH, null, NOW));
        rejected(INVALID, () -> Wanted.say(Category.FOOD, null, null, NOW));
    }

    @Test
    void anOfferEndsOnlyOnce() {
        final SupplyOffer offer = SupplyOffer.make(ONE, RICE, 3, false, NOW);
        final UUID lot = UUID.randomUUID();
        final SupplyOffer received = offer.receive(lot, NOW);
        assertThat(received.lotId()).isEqualTo(lot);
        assertThat(received.version()).isEqualTo(2);
        rejected(CHANGED, () -> received.decline("Ya no", NOW));
        assertThat(offer.decline("Está abierto", NOW).status()).isEqualTo(SupplyOffer.Status.DECLINED);
        rejected(INVALID, () -> offer.decline(" ", NOW));
        rejected(INVALID, () -> SupplyOffer.make(ONE, SYRUP, 3, false, NOW));
        assertThat(SupplyOffer.make(ONE, SYRUP, 3, true, NOW).isExpected()).isTrue();
        for (final int wrong : new int[] {0, Supply.MOST + 1}) {
            rejected(INVALID, () -> SupplyOffer.make(ONE, RICE, wrong, false, NOW));
        }
    }

    @Test
    void whatIsOnTheShelfChangesWithoutEverBeingLessThanNothing() {
        final Lot rice = Lot.receive(RICE, 5, TODAY, true, false, TODAY, NOW);
        assertThat(rice.prescription()).isFalse();
        assertThat(rice.add(2, NOW).take(7, TODAY, NOW).quantity()).isZero();
        rejected("NOT_ENOUGH", () -> rice.take(6, TODAY, NOW));
        rejected(INVALID, () -> rice.take(0, TODAY, NOW));
        rejected("EXPIRED", () -> rice.take(1, TODAY.plusDays(1), NOW));
        assertThat(rice.count(0, NOW).quantity()).isZero();
        for (final int wrong : new int[] {-1, Supply.MOST + 1}) {
            rejected(INVALID, () -> rice.count(wrong, NOW));
        }
        rejected(CHANGED, () -> rice.check(ONE, false, TODAY, NOW));
        assertThat(rice.warn(NOW).warned()).isTrue();
        rejected(INVALID, () -> Lot.receive(RICE, 5, null, false, false, TODAY, NOW));
        rejected(INVALID, () -> Lot.receive(RICE, 5, TODAY.minusDays(1), false, false, TODAY, NOW));
        assertThat(Lot.receive(SHOES, 1, null, false, false, TODAY, NOW).isExpired(TODAY)).isFalse();
    }

    @Test
    void aMedicineWaitsUntilSomeoneChecksIt() {
        rejected(INVALID, () -> Lot.receive(SYRUP, 1, TODAY, false, false, TODAY, NOW));
        final Lot syrup = Lot.receive(SYRUP, 2, TODAY, false, true, TODAY, NOW);
        rejected("NOT_CHECKED", () -> syrup.take(1, TODAY, NOW));
        rejected("EXPIRED", () -> syrup.check(ONE, false, TODAY.plusDays(1), NOW));
        assertThat(syrup.check(ONE, false, TODAY, NOW).prescription()).isFalse();
        final Lot checked = syrup.check(ONE, true, TODAY, NOW);
        rejected(CHANGED, () -> checked.check(ONE, true, TODAY, NOW));
        final Delivery delivery = Delivery.toPerson(List.of(Delivery.Line.of(checked, 1)), ONE, NOW);
        assertThat(delivery.hasMedicines()).isTrue();
        assertThat(delivery.done()).isFalse();
        rejected("PRESCRIPTION_NEEDED", () -> delivery.requireGood(false, TODAY));
        rejected("EXPIRED", () -> delivery.requireGood(true, TODAY.plusDays(1)));
        delivery.requireGood(true, TODAY);
        final Need need = Need.ask(ONE, null, "Un mercado", false, NOW);
        rejected(INVALID, () -> need.prepare(delivery, NOW));
        final Need ready = Need.ask(ONE, null, "Un jarabe", true, NOW).prepare(delivery, NOW);
        assertThat(ready.deliveryId()).isEqualTo(delivery.id());
        assertThat(ready.release(NOW).deliveryId()).isNull();
        assertThat(ready.hand(NOW).confirm(NOW).deliveryId()).isEqualTo(delivery.id());
    }

    @Test
    void anInstitutionSignsAndADistributionSaysWhatItWasFor() {
        final List<Delivery.Line> lines = List.of(
                Delivery.Line.of(Lot.receive(SHOES, 5, null, false, false, TODAY, NOW), 2),
                Delivery.Line.of(Lot.receive(RICE, 5, TODAY, false, false, TODAY, NOW), 1));
        final Delivery signed = Delivery.toInstitution("Alcaldía", "Rosa Mena", "Gestora", lines, ONE, NOW);
        assertThat(signed.describe()).isEqualTo("Zapatos talla 38, 2 unidades; Arroz, 1 kilo");
        assertThat(signed.toString()).doesNotContain("Rosa");
        assertThat(signed.needsPrescription()).isFalse();
        assertThat(signed.hasMedicines()).isFalse();
        rejected(INVALID, () -> Delivery.toInstitution("Alcaldía", null, "Gestora", lines, ONE, NOW));
        rejected(INVALID, () -> Delivery.within(" ", lines, ONE, NOW));
        assertThat(Delivery.within("Jornada", lines, ONE, NOW).kind()).isEqualTo(Delivery.Kind.INTERNAL);
        rejected(INVALID, () -> Movement.explained(ONE, Movement.Kind.COUNTED, 1, null, ONE, NOW));
        assertThat(Movement.explained(ONE, Movement.Kind.COUNTED, 1, " Conté mal ", ONE, NOW).reason())
                .isEqualTo("Conté mal");
        assertThat(SharingException.notAllowed().getCode()).isEqualTo("NOT_ALLOWED");
        assertThat(SharingException.onlyHealth().getCode()).isEqualTo("ONLY_HEALTH");
    }

    private static void rejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                each -> assertThat(each.getCode()).isEqualTo(code));
    }
}
