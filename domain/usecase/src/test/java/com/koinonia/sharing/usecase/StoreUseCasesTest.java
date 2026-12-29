package com.koinonia.sharing.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.notices.NoticeKind;
import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Measure;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.usecase.KeepStoreUseCase.Wish;
import com.koinonia.sharing.usecase.ManageStoreUseCase.Arrival;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StoreUseCasesTest extends SharingFixture {
    private static final String KEEPER = "keeper";
    private static final String NURSE = "nurse";
    private static final LocalDate LATER = TODAY.plusDays(200);
    private static final Supply TUNA = Supply.of(Category.FOOD, "Atún", " ", Measure.CAN);
    private static final Supply SHIRT = Supply.of(Category.CLOTHES, "Camiseta", "M", Measure.UNIT);
    private static final Supply SYRUP = Supply.of(Category.MEDICINES, "Jarabe para la tos", null, Measure.BOTTLE);

    @Test
    void theChurchSaysWhatItNeedsAndAnyoneReadsIt() {
        assertThat(bring.wanted()).isEmpty();
        manage.want(OFFICE, Category.CLOTHES, Wanted.Level.ENOUGH, " Ya hay mucha ropa; trae enlatados ");
        manage.want(PASTOR, Category.FOOD, Wanted.Level.URGENT, " ");
        manage.want(OFFICE, Category.FOOD, Wanted.Level.NEEDED, null);
        assertThat(bring.wanted()).extracting(Wanted::level)
                .containsExactly(Wanted.Level.ENOUGH, Wanted.Level.NEEDED);
        assertThat(bring.wanted().getFirst().note()).isEqualTo("Ya hay mucha ropa; trae enlatados");
        rejected("ONLY_COMMUNITY", () -> manage.want(KEEPER, Category.FOOD, Wanted.Level.NEEDED, null));
        rejected(INVALID, () -> manage.want(OFFICE, null, Wanted.Level.NEEDED, null));
        rejected(INVALID, () -> manage.want(OFFICE, Category.FOOD, null, null));
        rejected(INVALID, () -> manage.want(OFFICE, Category.FOOD, Wanted.Level.NEEDED, "x".repeat(161)));
    }

    @Test
    void theInventoryGrowsOnlyWhenSomeoneCountsWhatArrives() {
        bring.offer("ana", TUNA, 12, false);
        assertThat(notices.all()).containsExactlyInAnyOrder(sent(NoticeKind.STORE_WAITING, PASTOR),
                sent(NoticeKind.STORE_WAITING, OFFICE), sent(NoticeKind.STORE_WAITING, KEEPER));
        assertThat(manage.desk(KEEPER).lots()).isEmpty();
        assertThat(manage.desk(KEEPER).offers()).singleElement().satisfies(each -> {
            assertThat(each.giver()).isEqualTo("ana");
            assertThat(each.mine()).isFalse();
        });
        assertThat(deliver.waiting(KEEPER)).isEqualTo(1);
        final UUID offer = bring.own("ana").getFirst().id();
        manage.receive(KEEPER, offer, arrival(TUNA, 10, LATER));
        assertThat(bring.own("ana").getFirst().status()).isEqualTo(SupplyOffer.Status.RECEIVED);
        assertThat(told("ana")).hasSize(1);
        assertThat(lot().quantity()).isEqualTo(10);
        rejected(CHANGED, () -> manage.receive(KEEPER, offer, arrival(TUNA, 10, LATER)));
        rejected(CHANGED, () -> bring.withdraw("ana", offer));

        // Someone brings more of the same without the application.
        manage.receive(OFFICE, arrival(Supply.of(Category.FOOD, "atún", null, Measure.CAN), 5, LATER));
        assertThat(lot().quantity()).isEqualTo(15);
        manage.receive(OFFICE, arrival(TUNA, 5, LATER.plusDays(1)));
        assertThat(supplies.lots).hasSize(2);
        assertThat(manage.movements(KEEPER, lot().id())).extracting(each -> each.movement().change())
                .containsExactly(5, 10);
        assertThat(manage.movements(KEEPER, lot().id()).getFirst().who()).isEqualTo(OFFICE);
        rejected(NOT_FOUND, () -> manage.movements(NURSE, lot().id()));
    }

    @Test
    void whatIsNotGoodDoesNotGoIn() {
        rejected(INVALID, () -> manage.receive(OFFICE, arrival(TUNA, 5, null)));
        rejected(INVALID, () -> manage.receive(OFFICE, arrival(TUNA, 5, TODAY.minusDays(1))));
        rejected(INVALID, () -> manage.receive(OFFICE, arrival(TUNA, 0, LATER)));
        rejected(INVALID, () -> manage.receive(OFFICE, new Arrival(SYRUP, 1, LATER, false, false)));
        rejected(INVALID, () -> bring.offer("ana", SYRUP, 1, false));
        rejected(INVALID, () -> Supply.of(null, "Algo", null, Measure.UNIT));
        rejected(INVALID, () -> Supply.of(Category.OTHER, "Algo", null, null));
        rejected(INVALID, () -> Supply.of(Category.OTHER, "Algo", "x".repeat(21), Measure.UNIT));
        for (int each = 0; each < BringSuppliesUseCase.MAX_OFFERS; each++) {
            bring.offer("ana", SHIRT, 1, false);
        }
        rejected("TOO_MANY", () -> bring.offer("ana", SHIRT, 1, false));
        bring.withdraw("ana", bring.own("ana").getFirst().id());
        final UUID mine = bring.own("ana").getFirst().id();
        rejected(NOT_FOUND, () -> bring.withdraw("beto", mine));
        manage.decline(OFFICE, mine, "Está muy gastada");
        assertThat(bring.own("ana").getFirst().reason()).isEqualTo("Está muy gastada");
        bring.offer(KEEPER, SHIRT, 3, false);
        final UUID own = bring.own(KEEPER).getFirst().id();
        rejected("SOMEONE_ELSE", () -> manage.receive(KEEPER, own, arrival(SHIRT, 3, null)));
    }

    @Test
    void onlyWhoWorksInItSeesItAndMedicinesAreForTheHealthTeam() {
        rejected("NOT_ALLOWED", () -> manage.desk("ana"));
        assertThat(store.team("ana").works()).isFalse();
        assertThat(deliver.waiting("ana")).isZero();
        rejected("NOT_ALLOWED", () -> manage.receive(KEEPER, medicine(1, false)));
        rejected("NOT_ALLOWED", () -> manage.receive(NURSE, arrival(TUNA, 1, LATER)));
        bring.offer("ana", SYRUP, 2, true);
        assertThat(manage.desk(KEEPER).offers()).isEmpty();
        assertThat(manage.desk(NURSE).offers()).isEmpty();
        final UUID offer = bring.own("ana").getFirst().id();
        rejected(NOT_FOUND, () -> manage.decline(KEEPER, offer, "No se puede"));
        manage.receive(OFFICE, offer, medicine(2, false));
        assertThat(notices.all()).contains(sent(NoticeKind.MEDICINE_WAITING, NURSE));
        assertThat(manage.desk(KEEPER).lots()).isEmpty();
        assertThat(manage.desk(NURSE).lots()).hasSize(1);
        assertThat(deliver.waiting(NURSE)).isEqualTo(1);
        rejected("NOT_CHECKED", () -> deliver.toInstitution(OFFICE, "Hospital", "Rosa Mena", "Jefe", wish(1)));
        rejected(NOT_FOUND, () -> manage.approve(OFFICE, lot().id(), false));
        checkers.add(id("ana"));
        rejected("SOMEONE_ELSE", () -> manage.approve("ana", lot().id(), false));
        manage.approve(NURSE, lot().id(), true);
        assertThat(lot().prescription()).isTrue();
        rejected(NOT_FOUND, () -> manage.approve(NURSE, lot().id(), true));

        manage.receive(NURSE, medicine(3, false));
        final Lot other = List.copyOf(supplies.lots.values()).getLast();
        manage.refuse(NURSE, other.id(), "La caja está abierta");
        assertThat(manage.desk(NURSE).lots()).hasSize(1);
        assertThat(supplies.movements.getLast().change()).isEqualTo(-3);
    }

    @Test
    void everyCorrectionSaysWhy() {
        manage.receive(OFFICE, arrival(SHIRT, 8, null));
        final UUID id = lot().id();
        rejected(INVALID, () -> manage.count(KEEPER, id, 7, " ", 1));
        rejected(INVALID, () -> manage.count(KEEPER, id, 8, "Conté otra vez", 1));
        rejected(INVALID, () -> manage.count(KEEPER, id, -1, "Conté otra vez", 1));
        manage.count(KEEPER, id, 7, "Conté otra vez", 1);
        rejected(CHANGED, () -> manage.discard(KEEPER, id, 2, "Con moho", 1));
        rejected("NOT_ENOUGH", () -> manage.discard(KEEPER, id, 8, "Con moho", 2));
        manage.discard(KEEPER, id, 2, "Con moho", 2);
        assertThat(lot().quantity()).isEqualTo(5);
        assertThat(manage.movements(KEEPER, id)).extracting(each -> each.movement().kind())
                .containsExactly(Movement.Kind.DISCARDED, Movement.Kind.COUNTED, Movement.Kind.RECEIVED);
    }

    @Test
    void anInstitutionSignsWhatItTakesAndNothingLeavesWithoutStock() {
        manage.receive(OFFICE, arrival(SHIRT, 8, null));
        rejected("NOT_ENOUGH", () -> deliver.toInstitution(KEEPER, "Alcaldía", "Rosa Mena", "Gestora", wish(9)));
        rejected(INVALID, () -> deliver.toInstitution(KEEPER, "Alcaldía", "Rosa Mena", " ", wish(1)));
        rejected(INVALID, () -> deliver.within(KEEPER, "Mercados", List.of()));
        rejected(INVALID, () -> deliver.within(KEEPER, "Mercados",
                List.of(new Wish(lot().id(), 1), new Wish(lot().id(), 1))));
    }

    @Test
    void whatLeftIsListedWithWhoGaveIt() {
        manage.receive(OFFICE, arrival(SHIRT, 8, null));
        final UUID signed = deliver.toInstitution(KEEPER, "Alcaldía de Cali", "Rosa Mena", "Gestora", wish(3));
        final UUID shared = deliver.within(OFFICE, "Jornada del sábado", wish(5));
        assertThat(lot().quantity()).isZero();
        assertThat(deliver.deliveries(KEEPER)).hasSize(2);
        assertThat(deliver.deliveries(NURSE)).isEmpty();
        assertThat(deliver.delivery(OFFICE, signed).who()).isEqualTo(KEEPER);
        assertThat(deliver.delivery(OFFICE, shared).delivery().recipient()).isNull();
        assertThat(deliver.delivery(OFFICE, signed).delivery().describe())
                .isEqualTo("Camiseta talla M, 3 unidades");
        rejected(NOT_FOUND, () -> deliver.delivery(NURSE, signed));
        assertThat(kinds()).contains(Kind.SUPPLIES_DELIVERED);
    }

    @Test
    void aPersonReceivesFromTheInventoryAndWhoHandsItReadsOnlyWhat() {
        manage.receive(OFFICE, arrival(TUNA, 6, LATER));
        give.ask("beto", null, "Estamos sin mercado", false);
        rejected("ONLY_COMMUNITY", () -> deliver.prepare(KEEPER, need().id(), wish(2), 1));
        rejected(CHANGED, () -> deliver.prepare(OFFICE, need().id(), wish(2), 2));
        deliver.prepare(OFFICE, need().id(), wish(2), 1);
        assertThat(lot().quantity()).isEqualTo(4);
        assertThat(give.own("beto").needs().getFirst().delivery().describe()).isEqualTo("Atún, 2 latas");
        assertThat(attend.desk(OFFICE).needs().getFirst().delivery()).isNotNull();
        assertThat(deliver.waiting(KEEPER)).isEqualTo(1);
        assertThat(deliver.handovers(NURSE)).isEmpty();
        assertThat(deliver.handovers(KEEPER)).singleElement().satisfies(each -> {
            assertThat(each.person()).isEqualTo("beto");
            assertThat(each.able()).isTrue();
            assertThat(each).hasToString("Handover[hidden]");
        });
        rejected(NOT_FOUND, () -> deliver.delivery(OFFICE, need().deliveryId()));

        // Nobody came: it goes back, and it is prepared again.
        attend.release(OFFICE, need().id(), 2);
        assertThat(lot().quantity()).isEqualTo(6);
        assertThat(supplies.deliveries).isEmpty();
        assertThat(supplies.movements.getLast().kind()).isEqualTo(Movement.Kind.PUT_BACK);
        rejected(NOT_FOUND, () -> deliver.hand(KEEPER, need().id(), false, 3));
        deliver.prepare(OFFICE, need().id(), wish(1), 3);
        rejected(CHANGED, () -> attend.hand(OFFICE, need().id(), false, 4));
        rejected(CHANGED, () -> deliver.hand(KEEPER, need().id(), false, 3));
        deliver.hand(KEEPER, need().id(), false, 4);
        give.confirm("beto", need().id());
        assertThat(need().status()).isEqualTo(Need.Status.CONFIRMED);
        assertThat(supplies.finished).containsExactly(need().deliveryId());
        assertThat(lot().quantity()).isEqualTo(5);
    }

    @Test
    void aMedicineIsHandedOverOnlyByTheHealthTeamWithThePrescription() {
        manage.receive(OFFICE, medicine(3, true));
        manage.approve(NURSE, lot().id(), false);
        give.ask("beto", null, "Un mercado", false);
        rejected(INVALID, () -> deliver.prepare(OFFICE, need().id(), wish(1), 1));
        give.stopAsking("beto", need().id());
        // What failed took nothing in a real transaction; here it did.
        final int left = lot().quantity();
        give.ask("beto", null, "Un jarabe", true);
        deliver.prepare(OFFICE, need().id(), wish(1), 1);
        assertThat(deliver.handovers(KEEPER)).isEmpty();
        assertThat(deliver.handovers(OFFICE).getFirst().able()).isFalse();
        rejected("ONLY_HEALTH", () -> deliver.hand(OFFICE, need().id(), true, 2));
        rejected(NOT_FOUND, () -> deliver.hand(KEEPER, need().id(), true, 2));
        rejected("PRESCRIPTION_NEEDED", () -> deliver.hand(NURSE, need().id(), false, 2));
        accounts.put("otra", id("beto"));
        checkers.add(id("beto"));
        rejected("SOMEONE_ELSE", () -> deliver.hand("beto", need().id(), true, 2));
        deliver.hand(NURSE, need().id(), true, 2);
        assertThat(kinds()).contains(Kind.PRESCRIPTION_SEEN);
        assertThat(lot().quantity()).isEqualTo(left - 1);
        rejected("PRESCRIPTION_NEEDED", () -> deliver.within(NURSE, "Jornada de salud", wish(1)));
        manage.receive(OFFICE, medicine(3, false));
        final Lot free = List.copyOf(supplies.lots.values()).getLast();
        manage.approve(NURSE, free.id(), false);
        final List<Wish> some = List.of(new Wish(free.id(), 1));
        rejected("ONLY_HEALTH", () -> deliver.within(OFFICE, "Jornada de salud", some));
        deliver.within(NURSE, "Jornada de salud", some);
        assertThat(deliver.deliveries(KEEPER)).isEmpty();
        assertThat(deliver.deliveries(NURSE)).singleElement()
                .extracting(each -> each.delivery().kind()).isEqualTo(Delivery.Kind.INTERNAL);
    }

    @Test
    void theChurchIsToldBeforeSomethingExpiresAndThenItDoesNotLeave() {
        manage.receive(OFFICE, arrival(TUNA, 6, TODAY.plusDays(31)));
        give.ask("beto", null, "Estamos sin mercado", false);
        deliver.prepare(OFFICE, need().id(), wish(1), 1);
        final int before = notices.all().size();
        assertThat(review.review()).isZero();
        now = now.plus(Duration.ofDays(1));
        assertThat(review.review()).isEqualTo(1);
        assertThat(notices.all()).hasSize(before + 3).contains(sent(NoticeKind.STORE_WAITING, KEEPER));
        assertThat(review.review()).isZero();
        assertThat(manage.desk(KEEPER).lots().getFirst().soon()).isTrue();
        now = now.plus(Duration.ofDays(31));
        assertThat(manage.desk(KEEPER).lots().getFirst().expired()).isTrue();
        rejected("EXPIRED", () -> deliver.within(KEEPER, "Mercados", wish(1)));
        rejected("EXPIRED", () -> deliver.hand(KEEPER, need().id(), false, 2));
        rejected("EXPIRED", () -> {
            supplies.lots.clear();
            supplies.addLot(new Lot(UUID.randomUUID(), SYRUP, 1, TODAY, false, null, true, now, now, 1));
            manage.approve(NURSE, lot().id(), false);
        });
    }

    @Test
    void whatNobodyPicksUpGoesBackAndWhoWithdrawsIsForgotten() {
        bring.offer("beto", TUNA, 6, false);
        manage.receive(OFFICE, bring.own("beto").getFirst().id(), arrival(TUNA, 6, TODAY.plusDays(400)));
        give.ask("beto", null, "Estamos sin mercado", false);
        deliver.prepare(OFFICE, need().id(), wish(2), 1);
        now = now.plus(Duration.ofDays(181));
        // What was set apart, and the offer that ended long ago.
        assertThat(review.review()).isEqualTo(2);
        assertThat(gifts.needs).isEmpty();
        assertThat(lot().quantity()).isEqualTo(6);

        bring.offer("beto", TUNA, 6, false);
        give.ask("beto", null, "Estamos sin mercado", false);
        deliver.prepare(OFFICE, need().id(), wish(2), 1);
        review.erase(id("beto"));
        assertThat(supplies.offers).isEmpty();
        assertThat(gifts.needs).isEmpty();
        assertThat(lot().quantity()).isEqualTo(6);
    }

    private Lot lot() {
        return supplies.lots.values().iterator().next();
    }

    private List<Wish> wish(int quantity) {
        return List.of(new Wish(lot().id(), quantity));
    }

    private static Arrival arrival(Supply supply, int quantity, LocalDate expiresOn) {
        return new Arrival(supply, quantity, expiresOn, false, false);
    }

    private static Arrival medicine(int quantity, boolean prescription) {
        return new Arrival(SYRUP, quantity, LATER, prescription, true);
    }
}
