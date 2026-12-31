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
import com.koinonia.volunteers.MedicineCheckers;
import com.koinonia.volunteers.StoreKeepers;
import java.lang.reflect.Proxy;
import java.time.Clock;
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

/** A small church in memory, for the tests of the whole module. */
abstract class SharingFixture {
    static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    static final String NOT_FOUND = "NOT_FOUND";
    static final String CHANGED = "SHARING_CHANGED";
    static final String INVALID = "INVALID_SHARING";
    static final String PHONE = "3001234567";
    static final String OFFICE = "ximena";
    static final String PASTOR = "pastor";

    final Map<String, UUID> accounts = new LinkedHashMap<>();
    final Set<UUID> strangers = new LinkedHashSet<>();
    final Set<UUID> withoutConsent = new LinkedHashSet<>();
    final Set<UUID> minors = new LinkedHashSet<>();
    final Set<UUID> hidden = new LinkedHashSet<>();
    final Set<UUID> apart = new LinkedHashSet<>();
    final Set<UUID> checkers = new LinkedHashSet<>();
    final Set<UUID> keepers = new LinkedHashSet<>();
    final SentNotices notices = new SentNotices();
    final InMemoryGifts gifts = new InMemoryGifts();
    final InMemoryLoans loans = new InMemoryLoans();
    final InMemorySupplies supplies = new InMemorySupplies();
    Instant now = Instant.parse("2026-12-29T15:00:00Z");
    final Clock clock = new Clock() {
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
    GiveUseCase give;
    AttendSharingUseCase attend;
    CheckMedicinesUseCase check;
    LendUseCase lend;
    MediateLoansUseCase mediate;
    ReviewSharingUseCase review;
    KeepStoreUseCase store;
    BringSuppliesUseCase bring;
    ManageStoreUseCase manage;
    DeliverSuppliesUseCase deliver;
    ManageKitsUseCase kits;

    @BeforeEach
    void aChurch() {
        for (final String name : List.of("ana", "beto", "caro", PASTOR, OFFICE, "nurse", "otherpastor", "keeper")) {
            accounts.put(name, UUID.randomUUID());
        }
        checkers.add(id("nurse"));
        keepers.add(id("keeper"));
        final People people = fake(People.class, (method, given) -> switch (method) {
            case "caller" -> identity(id((String) given[0]));
            case "isInCommunity" -> !strangers.contains(given[0]);
            case "mayLook" -> !strangers.contains(id((String) given[0]));
            default -> ((Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList();
        });
        final Set<String> pastors = Set.of(PASTOR, "otherpastor");
        final NeedsOffice office = fake(NeedsOffice.class, (method, given) -> switch (method) {
            case "officers" -> List.of(identity(id(PASTOR)), identity(id(OFFICE)));
            case "pastors" -> List.of(identity(id(PASTOR)), identity(id("otherpastor")));
            case "isPastor" -> pastors.contains(given[0]);
            case "isOfficer" -> pastors.contains(given[0]) || OFFICE.equals(given[0]);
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
        final StoreKeepers storeKeepers = fake(StoreKeepers.class, (method, given) ->
                method.equals("keepers") ? List.copyOf(keepers) : keepers.contains(given[0]));
        store = new KeepStoreUseCase(keep, office, storeKeepers, medicineCheckers, supplies);
        bring = new BringSuppliesUseCase(keep, store, supplies, DIRECT);
        manage = new ManageStoreUseCase(keep, store, office, medicineCheckers, supplies, DIRECT);
        deliver = new DeliverSuppliesUseCase(keep, store, manage, office, medicineCheckers, gifts, supplies, DIRECT);
        kits = new ManageKitsUseCase(keep, store, office, new InMemoryKits(), supplies, DIRECT);
        give = new GiveUseCase(keep, store, gifts, supplies, DIRECT);
        attend = new AttendSharingUseCase(keep, office, medicineCheckers, give, gifts, loans, supplies, DIRECT);
        check = new CheckMedicinesUseCase(keep, medicineCheckers, give, attend, gifts, DIRECT);
        lend = new LendUseCase(keep, loans, DIRECT);
        mediate = new MediateLoansUseCase(keep, office, lend, loans, DIRECT);
        review = new ReviewSharingUseCase(keep, give, lend, gifts, loans, store, supplies, DIRECT);
    }

    void publishThing() {
        lend.offer("ana", "Taladro", "Con brocas", "Devolverlo limpio");
        final Thing last = List.copyOf(loans.things.values()).getLast();
        attend.publishThing(OFFICE, last.id(), 1);
    }

    /** From today until the day after tomorrow. */
    void lentToBeto() {
        publishThing();
        borrow("beto", 0, 2);
        final UUID id = loanOf("beto").id();
        lend.answer("ana", id, true, PHONE);
        lend.confirm("ana", id, Loan.Status.ACCEPTED);
        lend.confirm("beto", id, Loan.Status.ACCEPTED);
    }

    void borrow(String who, int first, int last) {
        lend.ask(who, thing().id(), TODAY.plusDays(first), TODAY.plusDays(last), "Para una mudanza", PHONE);
    }

    Gift gift() {
        return gifts.gifts.values().iterator().next();
    }

    Gift lastGift() {
        return List.copyOf(gifts.gifts.values()).getLast();
    }

    Need need() {
        return gifts.needs.values().iterator().next();
    }

    Thing thing() {
        return loans.things.values().iterator().next();
    }

    Loan loanOf(String who) {
        return loans.findByBorrower(id(who)).getFirst();
    }

    List<Kind> kinds() {
        return loans.log.stream().map(SharingEvent::kind).toList();
    }

    List<Sent> told(String who) {
        return notices.all().stream().filter(each -> each.equals(sent(NoticeKind.SHARING_CHANGED, who))).toList();
    }

    Sent sent(NoticeKind kind, String who) {
        return new Sent(kind, id(who));
    }

    UUID id(String name) {
        return accounts.get(name);
    }

    Identity identity(UUID id) {
        return new Identity(id, accounts.entrySet().stream().filter(each -> each.getValue().equals(id)).findFirst()
                .orElseThrow().getKey(), "ABCD1234");
    }

    static void rejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                each -> assertThat(each.getCode()).isEqualTo(code));
    }

    static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, given) -> answer.to(method.getName(), given)));
    }

    interface Answer {
        Object to(String method, Object[] given);
    }
}
