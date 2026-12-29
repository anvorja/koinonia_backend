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

class SharingModelTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final UUID ONE = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final String CHANGED = "SHARING_CHANGED";
    private static final String INVALID = "INVALID_SHARING";

    @Test
    void aGiftIsPublishedAssignedBroughtAndHandedOver() {
        final Gift gift = Gift.offer(ONE, " Coche de bebé ", " ", null, TODAY, NOW);
        assertThat(gift.title()).isEqualTo("Coche de bebé");
        assertThat(gift.details()).isNull();
        rejected(CHANGED, () -> gift.assign(NOW));
        rejected(CHANGED, () -> gift.arrive(NOW));
        final Gift assigned = gift.publish(NOW).assign(NOW);
        assertThat(assigned.isReady()).isFalse();
        rejected(CHANGED, () -> assigned.hand(false, TODAY, NOW));
        final Gift here = assigned.arrive(NOW);
        assertThat(here.isReady()).isTrue();
        assertThat(here.needsCheck()).isFalse();
        rejected(CHANGED, () -> here.arrive(NOW));
        final Gift handed = here.hand(false, TODAY, NOW);
        assertThat(handed.status()).isEqualTo(Gift.Status.HANDED);
        rejected(CHANGED, () -> handed.reject("Ya no", NOW));
        assertThat(here.release(NOW).status()).isEqualTo(Gift.Status.AVAILABLE);
        assertThat(gift.reject("No recibimos esto", NOW).reason()).isEqualTo("No recibimos esto");
        rejected(INVALID, () -> gift.reject(" ", NOW));
        rejected(INVALID, () -> Gift.offer(ONE, "x", null, null, TODAY, NOW));
        rejected(INVALID, () -> Gift.offer(ONE, "x".repeat(81), null, null, TODAY, NOW));
    }

    @Test
    void aMedicineIsHandedOverOnlyCheckedInDateAndWithItsPrescription() {
        rejected(INVALID, () -> Gift.Medicine.offered(TODAY, false, false));
        for (final LocalDate wrong : new LocalDate[] {null, TODAY.minusDays(1)}) {
            rejected(INVALID, () -> Gift.offer(ONE, "Amoxicilina", null,
                    Gift.Medicine.offered(wrong, true, true), TODAY, NOW));
        }
        final Gift gift = Gift.offer(ONE, "Amoxicilina", null, Gift.Medicine.offered(TODAY, false, true), TODAY, NOW);
        final Gift here = gift.publish(NOW).assign(NOW).arrive(NOW);
        assertThat(here.needsCheck()).isTrue();
        assertThat(here.isReady()).isFalse();
        rejected("NOT_CHECKED", () -> here.hand(true, TODAY, NOW));
        rejected("SOMEONE_ELSE", () -> here.check(ONE, true, TODAY, NOW));
        rejected("EXPIRED", () -> here.check(OTHER, true, TODAY.plusDays(1), NOW));
        final Gift checked = here.check(OTHER, true, TODAY, NOW);
        assertThat(checked.isReady()).isTrue();
        rejected(CHANGED, () -> checked.check(OTHER, true, TODAY, NOW));
        rejected("PRESCRIPTION_NEEDED", () -> checked.hand(false, TODAY, NOW));
        rejected("EXPIRED", () -> checked.hand(true, TODAY.plusDays(1), NOW));
        assertThat(checked.hand(true, TODAY, NOW).status()).isEqualTo(Gift.Status.HANDED);
        assertThat(here.check(OTHER, false, TODAY, NOW).hand(false, TODAY, NOW).isMedicine()).isTrue();
    }

    @Test
    void aNeedWaitsUntilTheChurchChooses() {
        final Gift gift = Gift.offer(ONE, "Pañales etapa 3", null, null, TODAY, NOW).publish(NOW);
        final Gift medicine = Gift.offer(ONE, "Jarabe", null, new Gift.Medicine(TODAY, false, null), TODAY, NOW);
        final Need need = Need.ask(OTHER, null, "Pañales", false, NOW);
        assertThat(need.isOpen()).isTrue();
        rejected(INVALID, () -> need.assign(medicine, NOW));
        rejected(INVALID, () -> Need.ask(ONE, null, "Pañales", false, NOW).assign(gift, NOW));
        rejected(CHANGED, () -> need.hand(NOW));
        rejected(CHANGED, () -> need.release(NOW));
        final Need assigned = need.assign(gift, NOW);
        assertThat(assigned.isOpen()).isTrue();
        assertThat(assigned.release(NOW).giftId()).isNull();
        rejected(CHANGED, () -> assigned.decline("No hay", NOW));
        final Need done = assigned.hand(NOW).confirm(NOW);
        assertThat(done.isOpen()).isFalse();
        assertThat(done.version()).isEqualTo(4);
        assertThat(need.decline("Por ahora no hay", NOW).reason()).isEqualTo("Por ahora no hay");
        assertThat(need).asString().doesNotContain("Pañales");
        assertThat(Need.ask(OTHER, null, "Jarabe", true, NOW).assign(medicine, NOW).giftId())
                .isEqualTo(medicine.id());
    }

    @Test
    void aThingIsReadAgainAfterEachChange() {
        final Thing thing = Thing.offer(ONE, "Taladro", null, "Devolverlo limpio", NOW);
        assertThat(thing.isAvailable()).isFalse();
        final Thing published = thing.publish(NOW);
        assertThat(published.isAvailable()).isTrue();
        rejected(CHANGED, () -> published.publish(NOW));
        final Thing changed = published.change("Taladro rojo", "Con brocas", "Devolverlo limpio", NOW);
        assertThat(changed.status()).isEqualTo(Thing.Status.WAITING);
        assertThat(published.reject("Cambia el nombre", NOW).reason()).isEqualTo("Cambia el nombre");
        final Thing gone = published.withdraw(NOW);
        rejected(CHANGED, () -> gone.change("Taladro", null, "Ninguna", NOW));
        rejected(CHANGED, () -> gone.reject("No", NOW));
        rejected(INVALID, () -> Thing.offer(ONE, "Taladro", null, null, NOW));
    }

    @Test
    void aLoanHasSensibleDays() {
        for (final List<LocalDate> wrong : List.of(List.of(TODAY.minusDays(1), TODAY),
                List.of(TODAY.plusDays(91), TODAY.plusDays(92)), List.of(TODAY.plusDays(1), TODAY),
                List.of(TODAY, TODAY.plusDays(31)))) {
            rejected(INVALID, () -> ask(wrong.get(0), wrong.get(1)));
        }
        rejected(INVALID, () -> ask(null, TODAY));
        rejected(INVALID, () -> ask(TODAY, null));
        rejected(INVALID, () -> Loan.ask(ONE, OTHER, TODAY, TODAY, null, "12", NOW));
        assertThat(ask(TODAY.plusDays(90), TODAY.plusDays(120)).isOpen()).isTrue();
    }

    @Test
    void bothConfirmThatItWasLentAndThatItCameBack() {
        final Loan asked = ask(TODAY, TODAY.plusDays(2));
        assertThat(asked.takesDays()).isFalse();
        rejected(CHANGED, () -> asked.confirm(ONE, NOW));
        rejected(CHANGED, () -> asked.settle(NOW));
        final Loan accepted = asked.accept(null, NOW);
        assertThat(accepted.isOut()).isFalse();
        rejected(CHANGED, () -> accepted.accept(null, NOW));
        rejected(CHANGED, () -> accepted.decline(NOW));
        final Loan half = accepted.confirm(ONE, NOW);
        assertThat(half.ownerSaid()).isTrue();
        assertThat(half.isOut()).isTrue();
        assertThat(accepted.confirm(OTHER, NOW).isOut()).isTrue();
        assertThat(accepted.confirm(OTHER, NOW).confirm(ONE, NOW).status()).isEqualTo(Loan.Status.LENT);
        rejected(CHANGED, () -> half.confirm(ONE, NOW));
        rejected("STILL_OUT", () -> half.cancel(NOW));
        final Loan lent = half.confirm(OTHER, NOW);
        assertThat(lent.status()).isEqualTo(Loan.Status.LENT);
        assertThat(lent.borrowerPhone()).isNotNull();
        final Loan back = lent.confirm(OTHER, NOW).confirm(ONE, NOW);
        assertThat(back.status()).isEqualTo(Loan.Status.BACK);
        assertThat(back.borrowerPhone()).isNull();
        rejected(CHANGED, () -> back.cancel(NOW));
        assertThat(lent.settle(NOW).isOpen()).isFalse();
        assertThat(accepted.cancel(NOW).status()).isEqualTo(Loan.Status.CANCELLED);
        assertThat(asked.decline(NOW).status()).isEqualTo(Loan.Status.DECLINED);
        rejected(INVALID, () -> ask(TODAY.plusDays(1), TODAY.plusDays(1)).accept(null, NOW).confirm(ONE, NOW));
        rejected(CHANGED, () -> asked.accept(null, NOW.plusSeconds(5 * 86_400)));
        assertThat(lent).asString().doesNotContain("mudanza");
    }

    @Test
    void whatDidNotComeBackStillTakesTheDays() {
        final Loan lent = ask(TODAY, TODAY.plusDays(1)).accept(null, NOW).confirm(ONE, NOW).confirm(OTHER, NOW);
        assertThat(lent.overlaps(TODAY.plusDays(1), TODAY.plusDays(4), TODAY)).isTrue();
        assertThat(lent.overlaps(TODAY.plusDays(2), TODAY.plusDays(4), TODAY)).isFalse();
        assertThat(lent.overlaps(TODAY.minusDays(2), TODAY.minusDays(1), TODAY)).isFalse();
        final LocalDate late = TODAY.plusDays(5);
        assertThat(lent.overlaps(late, late, late)).isTrue();
    }

    @Test
    void eachOneMayBeForgotten() {
        final Loan lent = ask(TODAY, TODAY).accept("3007654321", NOW).confirm(ONE, NOW);
        final Loan borrower = lent.forgetting(OTHER, NOW);
        assertThat(borrower.message()).isNull();
        assertThat(borrower.borrowerPhone()).isNull();
        assertThat(borrower.ownerPhone()).isNotNull();
        assertThat(borrower.forget()).isTrue();
        final Loan owner = lent.forgetting(ONE, NOW);
        assertThat(owner.ownerPhone()).isNull();
        assertThat(owner.message()).isNotNull();
    }

    @Test
    void aProblemIsToldAboutSomethingLentAndAttendedOnce() {
        final Loan asked = ask(TODAY, TODAY);
        rejected(CHANGED, () -> Problem.report(asked, ONE, "Se dañó", NOW));
        final Loan out = asked.accept(null, NOW).confirm(ONE, NOW);
        final Problem problem = Problem.report(out, ONE, "Volvió sin una pieza", NOW);
        assertThat(problem.isReviewed()).isFalse();
        assertThat(problem).asString().doesNotContain("pieza");
        final Problem done = problem.review(OTHER, "Compran la pieza entre los dos", NOW);
        assertThat(done.isReviewed()).isTrue();
        rejected(CHANGED, () -> done.review(OTHER, "Otra vez", NOW));
        assertThat(Problem.report(out.settle(NOW), OTHER, "Ya lo pagué", NOW).loanId()).isEqualTo(out.id());
    }

    private static Loan ask(LocalDate first, LocalDate last) {
        return Loan.ask(UUID.randomUUID(), OTHER, first, last, "Para una mudanza", "3001234567", NOW);
    }

    private static void rejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                each -> assertThat(each.getCode()).isEqualTo(code));
    }
}
