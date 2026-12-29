package com.koinonia.sharing.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.notices.SentNotices.Sent;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.SharingEvent;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.usecase.KeepSharingUseCase.Requirement;
import com.koinonia.volunteers.MedicineCheckers;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SharingUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String CHANGED = "SHARING_CHANGED";
    private static final String INVALID = "INVALID_SHARING";
    private static final String PHONE = "3001234567";
    private static final String OFFICE = "ximena";
    private static final String PASTOR = "pastor";

    private final Map<String, UUID> accounts = new LinkedHashMap<>();
    private final Set<UUID> strangers = new LinkedHashSet<>();
    private final Set<UUID> withoutConsent = new LinkedHashSet<>();
    private final Set<UUID> minors = new LinkedHashSet<>();
    private final Set<UUID> hidden = new LinkedHashSet<>();
    private final Set<UUID> apart = new LinkedHashSet<>();
    private final Set<UUID> checkers = new LinkedHashSet<>();
    private final SentNotices notices = new SentNotices();
    private final InMemoryGifts gifts = new InMemoryGifts();
    private final InMemoryLoans loans = new InMemoryLoans();
    private Instant now = Instant.parse("2026-12-29T15:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private GiveUseCase give;
    private AttendSharingUseCase attend;
    private CheckMedicinesUseCase check;
    private LendUseCase lend;
    private MediateLoansUseCase mediate;
    private ReviewSharingUseCase review;

    @BeforeEach
    void aChurch() {
        for (final String name : List.of("ana", "beto", "caro", PASTOR, OFFICE, "nurse", "otherpastor")) {
            accounts.put(name, UUID.randomUUID());
        }
        checkers.add(id("nurse"));
        final People people = fake(People.class, (method, given) -> switch (method) {
            case "caller" -> identity(id((String) given[0]));
            case "isInCommunity" -> !strangers.contains(given[0]);
            default -> ((Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList();
        });
        final Set<String> pastors = Set.of(PASTOR, "otherpastor");
        final NeedsOffice office = fake(NeedsOffice.class, (method, given) -> switch (method) {
            case "officers" -> List.of(identity(id(PASTOR)), identity(id(OFFICE)));
            case "pastors" -> List.of(identity(id(PASTOR)), identity(id("otherpastor")));
            case "isPastor" -> pastors.contains(given[0]);
            default -> {
                if (!pastors.contains(given[0]) && !(method.equals("officer") && OFFICE.equals(given[0]))) {
                    throw SharingException.onlyCommunity();
                }
                yield identity(id((String) given[0]));
            }
        });
        final Consents consents = fake(Consents.class, (method, given) ->
                withoutConsent.contains(given[0]) ? Set.of() : Set.of(Purpose.PERSONAL_DATA));
        final Safeguards safeguards = fake(Safeguards.class, (method, given) -> method.equals("isProfileHidden")
                ? hidden.contains(given[0]) : apart.contains(given[0]) || apart.contains(given[1]));
        final MedicineCheckers medicineCheckers = fake(MedicineCheckers.class, (method, given) ->
                method.equals("cleared") ? List.copyOf(checkers) : checkers.contains(given[0]));
        final KeepSharingUseCase keep = new KeepSharingUseCase(people, fake(Quotas.class, (method, given) -> null),
                office, consents, safeguards, fake(MinorRecords.class, (method, given) -> !minors.contains(given[0])),
                loans, notices, clock);
        give = new GiveUseCase(keep, gifts, DIRECT);
        attend = new AttendSharingUseCase(keep, office, medicineCheckers, give, gifts, loans, DIRECT);
        check = new CheckMedicinesUseCase(keep, medicineCheckers, give, attend, gifts, DIRECT);
        lend = new LendUseCase(keep, loans, DIRECT);
        mediate = new MediateLoansUseCase(keep, office, lend, loans, DIRECT);
        review = new ReviewSharingUseCase(keep, give, lend, gifts, loans, DIRECT);
    }

    @Test
    void aGiftReachesWhoNeedsItAndNeitherLearnsWhoTheOtherIs() {
        give.offer("ana", "Coche de bebé", null, null);
        assertThat(notices.all()).containsExactlyInAnyOrder(sent(NoticeKind.SHARING_WAITING, PASTOR),
                sent(NoticeKind.SHARING_WAITING, OFFICE));
        assertThat(give.available("beto")).isEmpty();
        rejected(NOT_FOUND, () -> give.ask("beto", gift().id(), null, false));
        attend.publish(OFFICE, gift().id(), 1);
        rejected(CHANGED, () -> attend.publish(OFFICE, gift().id(), 1));
        assertThat(give.available("beto")).singleElement().extracting(Gift::title).isEqualTo("Coche de bebé");
        rejected(NOT_FOUND, () -> give.ask("ana", gift().id(), null, false));

        give.ask("beto", gift().id(), "algo", true);
        assertThat(need().what()).isEqualTo("Coche de bebé");
        assertThat(need().medicine()).isFalse();
        final AttendSharingUseCase.Desk desk = attend.desk(OFFICE);
        assertThat(desk.needs()).singleElement().satisfies(each -> {
            assertThat(each.person()).isEqualTo("beto");
            assertThat(each.gift()).isEqualTo(gift());
            assertThat(each.mine()).isFalse();
        });
        assertThat(desk.gifts().getFirst().giver()).isEqualTo("ana");
        assertThat(desk.medicinesChecked()).isTrue();
        attend.assign(OFFICE, need().id(), gift().id(), 1);
        assertThat(give.available("caro")).isEmpty();
        rejected(CHANGED, () -> attend.hand(OFFICE, need().id(), false, 2));
        attend.arrived(OFFICE, gift().id(), gift().version());
        assertThat(told("beto")).hasSize(2);
        attend.hand(OFFICE, need().id(), false, 2);
        rejected(CHANGED, () -> give.withdraw("ana", gift().id()));
        rejected(CHANGED, () -> give.stopAsking("beto", need().id()));
        rejected(NOT_FOUND, () -> give.confirm("caro", need().id()));
        give.confirm("beto", need().id());
        assertThat(need().status()).isEqualTo(Need.Status.CONFIRMED);
        assertThat(give.own("beto").needs()).singleElement().extracting(GiveUseCase.Asked::gift).isEqualTo(gift());
        assertThat(give.own("ana").gifts()).hasSize(1);
        assertThat(kinds()).containsExactly(Kind.GIFT_OFFERED, Kind.GIFT_PUBLISHED, Kind.NEED_ASKED, Kind.NEEDS_READ,
                Kind.NEED_ASSIGNED, Kind.GIFT_ARRIVED, Kind.NEED_HANDED, Kind.NEED_CONFIRMED);
    }

    @Test
    void onlyAdultsOfTheCommunityWithConsentTakePart() {
        strangers.add(id("ana"));
        rejected("ONLY_COMMUNITY", () -> give.offer("ana", "Una cuna", null, null));
        rejected("ONLY_COMMUNITY", () -> lend.available("ana"));
        withoutConsent.add(id("beto"));
        rejected("NOT_READY", () -> give.ask("beto", null, "Una cuna", false));
        assertThat(give.own("beto").requirement()).isEqualTo(Requirement.CONSENT);
        minors.add(id("caro"));
        rejected("NOT_READY", () -> lend.offer("caro", "Taladro", null, "Cuidarlo"));
        assertThat(give.own("caro").requirement()).isEqualTo(Requirement.ADULT);
        rejected("ONLY_COMMUNITY", () -> attend.desk("beto"));
    }

    @Test
    void nobodyKeepsTooManyNorAttendsTheirOwn() {
        for (int each = 0; each < GiveUseCase.MAX_GIFTS; each++) {
            give.offer(OFFICE, "Ropa de niño", null, null);
        }
        rejected("TOO_MANY", () -> give.offer(OFFICE, "Ropa de niño", null, null));
        rejected("SOMEONE_ELSE", () -> attend.publish(OFFICE, gift().id(), 1));
        assertThat(attend.waiting(OFFICE)).isZero();
        attend.refuse(PASTOR, gift().id(), "No está en buen estado", 1);
        give.offer(OFFICE, "Ropa de niño", null, null);
        for (int each = 0; each < GiveUseCase.MAX_NEEDS; each++) {
            give.ask(OFFICE, null, "Mercado", false);
        }
        rejected("TOO_MANY", () -> give.ask(OFFICE, null, "Mercado", false));
        rejected("SOMEONE_ELSE", () -> attend.decline(OFFICE, need().id(), "No hay", 1));
        attend.decline(PASTOR, need().id(), "Por ahora no hay", 1);
        for (int each = 0; each < LendUseCase.MAX_THINGS; each++) {
            lend.offer(OFFICE, "Silla", null, "Cuidarla");
        }
        rejected("TOO_MANY", () -> lend.offer(OFFICE, "Silla", null, "Cuidarla"));
        rejected("SOMEONE_ELSE", () -> attend.publishThing(OFFICE, thing().id(), 1));
        // Nine of the gifts, one more, four needs and every thing.
        assertThat(attend.waiting(PASTOR)).isEqualTo(10 + 4 + LendUseCase.MAX_THINGS);
        attend.refuseThing(PASTOR, thing().id(), "Escribe cómo es", 1);
        assertThat(thing().status()).isEqualTo(Thing.Status.RETURNED);
    }

    @Test
    void aMedicineIsPrivateAndSomeoneOfTheHealthFieldLooksAtIt() {
        give.offer("ana", "Amoxicilina", "Caja cerrada", GiveUseCase.medicine(TODAY.plusDays(30), true, true));
        attend.publish(OFFICE, gift().id(), 1);
        assertThat(give.available("beto")).isEmpty();
        rejected(NOT_FOUND, () -> give.ask("beto", gift().id(), null, false));
        give.ask("beto", null, "Un antibiótico", true);
        attend.assign(OFFICE, need().id(), gift().id(), 1);
        assertThat(check.desk("nurse").waiting()).isEmpty();
        attend.arrived(OFFICE, gift().id(), gift().version());
        assertThat(notices.all()).contains(sent(NoticeKind.MEDICINE_WAITING, "nurse"));
        // They know that there is something, and not yet that they may come for it.
        assertThat(told("beto")).hasSize(1);
        rejected("NOT_CHECKED", () -> attend.hand(OFFICE, need().id(), true, 2));
        assertThat(check.desk("caro").cleared()).isFalse();
        rejected(NOT_FOUND, () -> check.approve("caro", gift().id(), false));
        assertThat(check.desk("nurse").waiting()).hasSize(1);
        check.approve("nurse", gift().id(), false);
        assertThat(told("beto")).hasSize(2);
        rejected(NOT_FOUND, () -> check.approve("nurse", gift().id(), false));
        rejected("PRESCRIPTION_NEEDED", () -> attend.hand(OFFICE, need().id(), false, 2));
        attend.hand(OFFICE, need().id(), true, 2);
        assertThat(kinds()).contains(Kind.MEDICINE_CHECKED, Kind.PRESCRIPTION_SEEN);
    }

    @Test
    void aMedicineThatIsNotGoodLeavesThePersonWaiting() {
        checkers.add(id("ana"));
        give.offer("ana", "Jarabe", null, GiveUseCase.medicine(TODAY, false, true));
        attend.publish(OFFICE, gift().id(), 1);
        give.ask("beto", null, "Un jarabe", true);
        attend.assign(OFFICE, need().id(), gift().id(), 1);
        attend.arrived(OFFICE, gift().id(), gift().version());
        // Nobody checks what they gave.
        assertThat(check.desk("ana").waiting()).isEmpty();
        assertThat(notices.all()).doesNotContain(sent(NoticeKind.MEDICINE_WAITING, "ana"));
        check.refuse("nurse", gift().id(), "La caja está abierta");
        assertThat(gift().status()).isEqualTo(Gift.Status.RETURNED);
        assertThat(need().status()).isEqualTo(Need.Status.WAITING);
        assertThat(told("ana")).hasSize(3);

        give.offer("ana", "Suero", null, GiveUseCase.medicine(TODAY, false, true));
        final UUID suero = lastGift().id();
        attend.publish(OFFICE, suero, 1);
        attend.arrived(OFFICE, suero, 2);
        check.approve("nurse", suero, false);
        attend.assign(OFFICE, need().id(), suero, need().version());
        attend.hand(OFFICE, need().id(), false, need().version());
        assertThat(kinds()).doesNotContain(Kind.PRESCRIPTION_SEEN);
    }

    @Test
    void anyoneMayChangeTheirMindBeforeItIsHandedOver() {
        give.offer("ana", "Mercado", null, null);
        attend.publish(OFFICE, gift().id(), 1);
        give.ask("beto", null, "Comida para la semana", false);
        attend.assign(OFFICE, need().id(), gift().id(), 1);
        attend.release(OFFICE, need().id(), 2);
        assertThat(gift().status()).isEqualTo(Gift.Status.AVAILABLE);
        rejected(CHANGED, () -> attend.release(OFFICE, need().id(), 2));
        attend.assign(OFFICE, need().id(), gift().id(), need().version());
        rejected(NOT_FOUND, () -> give.withdraw("caro", gift().id()));
        give.withdraw("ana", gift().id());
        assertThat(gifts.gifts).isEmpty();
        assertThat(need().status()).isEqualTo(Need.Status.WAITING);
        rejected(CHANGED, () -> attend.release(OFFICE, need().id(), need().version()));
        rejected(CHANGED, () -> attend.hand(OFFICE, need().id(), false, need().version()));

        give.offer("ana", "Otro mercado", null, null);
        attend.publish(OFFICE, gift().id(), 1);
        attend.assign(OFFICE, need().id(), gift().id(), need().version());
        rejected(NOT_FOUND, () -> give.stopAsking("caro", need().id()));
        give.stopAsking("beto", need().id());
        assertThat(gifts.needs).isEmpty();
        assertThat(gift().status()).isEqualTo(Gift.Status.AVAILABLE);
        rejected(NOT_FOUND, () -> give.stopAsking("beto", UUID.randomUUID()));
        give.ask("beto", null, "Comida", false);
        give.stopAsking("beto", need().id());
        assertThat(gifts.needs).isEmpty();
    }

    @Test
    void aThingIsLentAndComesBack() {
        publishThing();
        assertThat(lend.available("beto")).singleElement().satisfies(each -> {
            assertThat(each.owner()).isEqualTo("ana");
            assertThat(each.mine()).isFalse();
            assertThat(each.taken()).isEmpty();
        });
        rejected(NOT_FOUND, () -> borrow("ana", 0, 2));
        borrow("beto", 0, 2);
        rejected(INVALID, () -> borrow("beto", 1, 3));
        borrow("caro", 2, 4);
        assertThat(notices.all()).contains(sent(NoticeKind.LOAN_ASKED, "ana"));
        rejected(NOT_FOUND, () -> lend.answer("beto", loanOf("beto").id(), true, null));
        lend.answer("ana", loanOf("beto").id(), true, PHONE);
        assertThat(loanOf("caro").status()).isEqualTo(Loan.Status.DECLINED);
        rejected("DAYS_TAKEN", () -> borrow("caro", 1, 5));
        assertThat(lend.available("caro").getFirst().taken()).hasSize(1);
        assertThat(lend.own("beto").borrowed()).singleElement().satisfies(each -> {
            assertThat(each.other()).isEqualTo("ana");
            assertThat(each.lending()).isFalse();
            assertThat(each.loan().ownerPhone()).isNotNull();
        });
        assertThat(lend.own("ana").lent()).extracting(LendUseCase.Mine::other).contains("beto", "caro");

        final UUID id = loanOf("beto").id();
        rejected(NOT_FOUND, () -> lend.confirm("caro", id, Loan.Status.ACCEPTED));
        rejected(CHANGED, () -> lend.confirm("ana", id, Loan.Status.LENT));
        lend.confirm("ana", id, Loan.Status.ACCEPTED);
        lend.confirm("beto", id, Loan.Status.ACCEPTED);
        rejected(CHANGED, () -> lend.confirm("beto", id, Loan.Status.ACCEPTED));
        rejected("STILL_OUT", () -> lend.cancel("beto", id));
        lend.confirm("beto", id, Loan.Status.LENT);
        lend.confirm("ana", id, Loan.Status.LENT);
        assertThat(loanOf("beto").status()).isEqualTo(Loan.Status.BACK);
        assertThat(loans.things).hasSize(1);
    }

    @Test
    void theOwnerDecidesAndMayTakeItAway() {
        publishThing();
        lend.change("ana", thing().id(), "Taladro grande", null, "Cuidarlo", 2);
        assertThat(lend.available("beto")).isEmpty();
        rejected(CHANGED, () -> lend.change("ana", thing().id(), "Taladro grande", null, "Cuidarlo", 2));
        attend.publishThing(OFFICE, thing().id(), 3);
        borrow("beto", 0, 0);
        lend.answer("ana", loanOf("beto").id(), false, null);
        assertThat(loanOf("beto").status()).isEqualTo(Loan.Status.DECLINED);
        borrow("caro", 0, 0);
        lend.answer("ana", loanOf("caro").id(), true, null);
        lend.cancel("caro", loanOf("caro").id());
        assertThat(told("ana")).isNotEmpty();
        rejected(NOT_FOUND, () -> lend.withdraw("beto", thing().id()));
        final int before = told("beto").size();
        borrow("beto", 3, 3);
        lend.withdraw("ana", thing().id());
        assertThat(told("beto")).hasSize(before + 1);
        assertThat(loans.things).isEmpty();
        assertThat(loans.loans).isEmpty();
    }

    @Test
    void peopleKeptApartOrHiddenNeverMeet() {
        publishThing();
        borrow("beto", 0, 0);
        apart.add(id("beto"));
        assertThat(lend.available("beto")).isEmpty();
        assertThat(lend.available("caro")).hasSize(1);
        rejected(CHANGED, () -> lend.answer("ana", loanOf("beto").id(), true, null));
        rejected(NOT_FOUND, () -> borrow("beto", 5, 5));
        hidden.add(id("ana"));
        assertThat(lend.available("caro")).isEmpty();
        assertThat(lend.available("ana")).hasSize(1);
        hidden.clear();
        strangers.add(id("ana"));
        assertThat(lend.available("caro")).isEmpty();
        strangers.clear();
        withoutConsent.add(id("ana"));
        assertThat(lend.available("caro")).isEmpty();
    }

    @Test
    void nobodyAsksForTooManyThings() {
        for (int each = 0; each <= LendUseCase.MAX_LOANS; each++) {
            publishThing();
        }
        final List<UUID> ids = List.copyOf(loans.things.keySet());
        ids.subList(0, LendUseCase.MAX_LOANS).forEach(each ->
                lend.ask("beto", each, TODAY, TODAY, null, null));
        rejected("TOO_MANY", () -> lend.ask("beto", ids.getLast(), TODAY, TODAY, null, null));
    }

    @Test
    void aPastorHelpsWhenSomethingWentWrong() {
        lentToBeto();
        final UUID id = loanOf("beto").id();
        rejected(NOT_FOUND, () -> mediate.report("caro", id, "No es mío"));
        mediate.report("beto", id, "Se dañó el motor");
        rejected(INVALID, () -> mediate.report("beto", id, "Se dañó el motor"));
        mediate.report("ana", id, "Me lo entregó dañado");
        assertThat(notices.all()).contains(sent(NoticeKind.SHARING_WAITING, "otherpastor"));
        assertThat(mediate.cases(OFFICE)).isEmpty();
        final List<MediateLoansUseCase.Case> cases = mediate.cases(PASTOR);
        assertThat(cases).hasSize(2);
        assertThat(cases.getFirst()).satisfies(each -> {
            assertThat(each.title()).isEqualTo("Taladro");
            assertThat(each.owner()).isEqualTo("ana");
            assertThat(each.borrower()).isEqualTo("beto");
            assertThat(each.isFromOwner()).isFalse();
            assertThat(each.isOut()).isTrue();
        });
        rejected("ONLY_COMMUNITY", () -> mediate.review(OFFICE, cases.getFirst().problem().id(), "Hablamos", true));
        mediate.review(PASTOR, cases.getFirst().problem().id(), "Lo arreglan entre los dos", false);
        assertThat(loanOf("beto").isOut()).isTrue();
        mediate.review(PASTOR, cases.getLast().problem().id(), "Ya no hay que devolverlo", true);
        assertThat(loanOf("beto").status()).isEqualTo(Loan.Status.BACK);
        rejected(CHANGED, () -> mediate.review(PASTOR, cases.getLast().problem().id(), "Otra vez", true));
        rejected(NOT_FOUND, () -> mediate.review(PASTOR, UUID.randomUUID(), "Otra vez", true));
        assertThat(lend.own("ana").lent().getFirst().problems()).hasSize(2);
    }

    @Test
    void aPastorDoesNotMediateInTheirOwnLoanAndTheCaseOutlivesTheThing() {
        lentToBeto();
        accounts.put(PASTOR, id("beto"));
        mediate.report("ana", loanOf("beto").id(), "No lo devuelve");
        assertThat(mediate.cases(PASTOR)).isEmpty();
        final UUID problem = mediate.cases("otherpastor").getFirst().problem().id();
        rejected("SOMEONE_ELSE", () -> mediate.review(PASTOR, problem, "Todo está bien", true));
        lend.confirm("ana", loanOf("beto").id(), Loan.Status.LENT);
        lend.confirm("beto", loanOf("beto").id(), Loan.Status.LENT);
        lend.withdraw("ana", thing().id());
        assertThat(mediate.cases("otherpastor")).hasSize(1);
        rejected(NOT_FOUND, () -> lend.withdraw("ana", thing().id()));
        mediate.review("otherpastor", problem, "Quedaron en paz", true);
    }

    @Test
    void withdrawingTheConsentForgetsEverythingButWhatIsStillLent() {
        give.offer("ana", "Mercado", null, null);
        attend.publish(OFFICE, gift().id(), 1);
        give.ask("ana", null, "Una cuna", false);
        give.ask("beto", null, "Comida", false);
        final UUID food = gifts.findNeedsOf(id("beto")).getFirst().id();
        attend.assign(OFFICE, food, gift().id(), 1);
        lentToBeto();
        borrow("caro", 10, 11);

        review.erase(id("ana"));
        assertThat(gifts.gifts).isEmpty();
        assertThat(gifts.needs.values()).singleElement().extracting(Need::status).isEqualTo(Need.Status.WAITING);
        assertThat(thing().status()).isEqualTo(Thing.Status.WITHDRAWN);
        assertThat(loans.loans.values()).singleElement().satisfies(each -> {
            assertThat(each.forget()).isTrue();
            assertThat(each.ownerPhone()).isNull();
        });
        lend.confirm("beto", loanOf("beto").id(), Loan.Status.LENT);
        lend.confirm("ana", loanOf("beto").id(), Loan.Status.LENT);
        assertThat(loans.loans).isEmpty();
        assertThat(loans.things).isEmpty();
        assertThat(kinds()).contains(Kind.ERASED);
    }

    @Test
    void aBorrowerIsForgottenToo() {
        lentToBeto();
        publishThing();
        final UUID other = List.copyOf(loans.things.keySet()).getLast();
        lend.ask("beto", other, TODAY.plusDays(3), TODAY.plusDays(4), "Para pintar", null);
        lend.ask("beto", other, TODAY.plusDays(8), TODAY.plusDays(9), null, null);
        lend.answer("ana", loans.findLoans(List.of(other)).getLast().id(), false, null);
        review.erase(id("beto"));
        assertThat(loans.loans.values()).singleElement().satisfies(each -> {
            assertThat(each.isOut()).isTrue();
            assertThat(each.message()).isNull();
        });
        lend.confirm("beto", loanOf("beto").id(), Loan.Status.LENT);
        lend.confirm("ana", loanOf("beto").id(), Loan.Status.LENT);
        assertThat(loans.loans).isEmpty();
        assertThat(loans.things).hasSize(2);
        lend.withdraw("ana", other);
        review.erase(id("ana"));
        assertThat(loans.things).isEmpty();
    }

    @Test
    void nothingWaitsForgotten() {
        lentToBeto();
        publishThing();
        final UUID other = List.copyOf(loans.things.keySet()).getLast();
        lend.ask("caro", other, TODAY, TODAY, null, null);
        lend.ask("caro", other, TODAY.plusDays(1), TODAY.plusDays(1), null, null);
        lend.answer("ana", loans.findLoans(List.of(other)).getLast().id(), true, null);
        assertThat(review.review()).isZero();
        final int before = told("beto").size();
        now = now.plus(Duration.ofDays(3));
        // The loan ended the day before, one request was never answered and the other was never handed over.
        assertThat(review.review()).isEqualTo(3);
        assertThat(told("beto")).hasSize(before + 1);
        assertThat(loans.findLoans(List.of(other))).extracting(Loan::status)
                .containsExactly(Loan.Status.DECLINED, Loan.Status.CANCELLED);
        now = now.plus(Duration.ofDays(1));
        assertThat(review.review()).isZero();
        now = now.plus(Duration.ofDays(6));
        assertThat(review.review()).isEqualTo(1);
        now = now.plus(Duration.ofDays(91));
        assertThat(review.review()).isGreaterThanOrEqualTo(2);
        assertThat(loans.loans.values()).singleElement().extracting(Loan::isOut).isEqualTo(true);
    }

    @Test
    void whatAnotherServerDidIsNotRepeated() {
        publishThing();
        borrow("beto", 0, 0);
        final Loan late = loanOf("beto");
        now = now.plus(Duration.ofDays(2));
        final List<Loan> seen = List.of(late);
        lend.answer("ana", late.id(), false, null);
        final InMemoryLoans behind = new InMemoryLoans() {
            @Override
            public List<Loan> findOpenLoans() {
                return seen;
            }
        };
        behind.loans.putAll(loans.loans);
        behind.things.putAll(loans.things);
        final KeepSharingUseCase keep = new KeepSharingUseCase(null, null, null, null, null, null, behind, notices,
                clock);
        final int before = notices.all().size();
        assertThat(new ReviewSharingUseCase(keep, give, new LendUseCase(keep, behind, DIRECT), gifts, behind, DIRECT)
                .review()).isZero();
        assertThat(notices.all()).hasSize(before);
    }

    private void publishThing() {
        lend.offer("ana", "Taladro", "Con brocas", "Devolverlo limpio");
        final Thing last = List.copyOf(loans.things.values()).getLast();
        attend.publishThing(OFFICE, last.id(), 1);
    }

    /** From today until the day after tomorrow. */
    private void lentToBeto() {
        publishThing();
        borrow("beto", 0, 2);
        final UUID id = loanOf("beto").id();
        lend.answer("ana", id, true, PHONE);
        lend.confirm("ana", id, Loan.Status.ACCEPTED);
        lend.confirm("beto", id, Loan.Status.ACCEPTED);
    }

    private void borrow(String who, int first, int last) {
        lend.ask(who, thing().id(), TODAY.plusDays(first), TODAY.plusDays(last), "Para una mudanza", PHONE);
    }

    private Gift gift() {
        return gifts.gifts.values().iterator().next();
    }

    private Gift lastGift() {
        return List.copyOf(gifts.gifts.values()).getLast();
    }

    private Need need() {
        return gifts.needs.values().iterator().next();
    }

    private Thing thing() {
        return loans.things.values().iterator().next();
    }

    private Loan loanOf(String who) {
        return loans.findByBorrower(id(who)).getFirst();
    }

    private List<Kind> kinds() {
        return loans.log.stream().map(SharingEvent::kind).toList();
    }

    private List<Sent> told(String who) {
        return notices.all().stream().filter(each -> each.equals(sent(NoticeKind.SHARING_CHANGED, who))).toList();
    }

    private Sent sent(NoticeKind kind, String who) {
        return new Sent(kind, id(who));
    }

    private UUID id(String name) {
        return accounts.get(name);
    }

    private Identity identity(UUID id) {
        return new Identity(id, accounts.entrySet().stream().filter(each -> each.getValue().equals(id)).findFirst()
                .orElseThrow().getKey(), "ABCD1234");
    }

    private static void rejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                each -> assertThat(each.getCode()).isEqualTo(code));
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, given) -> answer.to(method.getName(), given)));
    }

    private interface Answer {
        Object to(String method, Object[] given);
    }
}
