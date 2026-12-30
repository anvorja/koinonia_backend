package com.koinonia.family.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.access.Quotas;
import com.koinonia.family.model.Home;
import com.koinonia.family.model.HomeMember;
import com.koinonia.family.model.HomeStay;
import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorEvent;
import com.koinonia.family.model.Tie;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.TieStatus;
import com.koinonia.family.model.gateways.HomeRepository;
import com.koinonia.family.model.gateways.MinorRepository;
import com.koinonia.family.model.gateways.TieRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.MinorRecord;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class FamilyUseCasesTest {
    private static final LocalDate CHILD = LocalDate.parse("2015-03-10");

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC);
    private final Church church = new Church();
    private final Ties ties = new Ties();
    private final Minors minors = new Minors();
    private final Homes homes = new Homes();
    private final SentNotices notices = new SentNotices();
    private final MeetFamilyUseCase meet = new MeetFamilyUseCase(church, church, church, church, church, church);
    private final ManageTiesUseCase manageTies = new ManageTiesUseCase(meet, ties, notices, new Direct(), clock);
    private final ManageHomeUseCase manageHome =
            new ManageHomeUseCase(meet, homes, minors, church, notices, new Direct(), clock);
    private final ManageMinorsUseCase manageMinors =
            new ManageMinorsUseCase(meet, church, minors, church, new Direct(), clock);
    private final ReviewMinorsUseCase review = new ReviewMinorsUseCase(church, minors, church, new Direct(), clock);
    private final EraseFamilyUseCase erase = new EraseFamilyUseCase(ties, manageHome, manageMinors);
    private final ReadFamilyHistoryUseCase history = new ReadFamilyHistoryUseCase(meet, ties, homes, clock);
    private final UUID ana = church.add("ana");
    private final UUID luis = church.add("luis");
    private final UUID eva = church.add("eva");

    @Test
    void whoLivesTogetherIsKnownOnlyByTheirHome() {
        final Homes some = new Homes();
        final UUID home = UUID.randomUUID();
        final UUID adult = UUID.randomUUID();
        some.add(HomeMember.founder(home, adult, Instant.EPOCH));
        assertThat(new FindHouseholdsUseCase(some).of(List.of(adult, UUID.randomUUID()))).containsExactly(
                Map.entry(adult, home));
    }

    @Test
    void theOtherPersonIsToldThatSomethingWaits() {
        manageTies.propose("ana", "luis", TieKind.SIBLING);
        manageHome.open("ana", "Casa");
        manageHome.invite("ana", "eva");
        assertThat(notices.all()).containsExactly(new SentNotices.Sent(NoticeKind.FAMILY_ASKED, luis),
                new SentNotices.Sent(NoticeKind.HOME_INVITED, eva));
    }

    @Test
    void aTieCountsOnlyWhenBothAgreeAndEitherEndsIt() {
        manageTies.propose("ana", "luis", TieKind.SPOUSE);
        final ManageTiesUseCase.Relative asked = relative("luis");
        assertThat(asked.status()).isEqualTo(TieStatus.PENDING);
        assertThat(asked.sent()).isFalse();
        rejected("NOT_FOUND", () -> manageTies.answer("ana", asked.id(), true));
        rejected("NOT_FOUND", () -> manageTies.answer("eva", asked.id(), true));
        manageTies.answer("luis", asked.id(), true);
        assertThat(relative("ana").status()).isEqualTo(TieStatus.CONFIRMED);
        rejected("ALREADY_THERE", () -> manageTies.propose("luis", "ana", TieKind.OTHER));
        manageTies.end("luis", asked.id());
        assertThat(manageTies.list("ana")).isEmpty();
        manageTies.propose("ana", "luis", TieKind.SPOUSE);
        manageTies.answer("luis", relative("luis").id(), false);
        rejected("ALREADY_THERE", () -> manageTies.propose("ana", "luis", TieKind.SPOUSE));
    }

    /** AT-12: each tie is its own, and none of them comes with living together. */
    @Test
    void stepparentsAndStepsiblingsAreDifferentTiesAndLivingTogetherIsNone() {
        manageTies.propose("ana", "luis", TieKind.STEP_PARENT);
        manageTies.propose("ana", "eva", TieKind.STEP_SIBLING);
        assertThat(relative("luis").kind()).isEqualTo(TieKind.STEP_CHILD);
        assertThat(relative("eva").kind()).isEqualTo(TieKind.STEP_SIBLING);
        live("ana", "luis");
        assertThat(manageTies.list("luis")).hasSize(1);
        assertThat(manageHome.view("eva").home()).isEmpty();
        assertThat(manageMinors.list("luis")).isEmpty();
    }

    @Test
    void whoeverCannotTakePartIsNotFoundAndIsToldWhyWhenItIsThem() {
        rejected("INVALID_FAMILY", () -> manageTies.propose("ana", "ana", TieKind.OTHER));
        rejected("PERSON_NOT_FOUND", () -> manageTies.propose("ana", null, TieKind.OTHER));
        church.apart = true;
        notFound();
        church.apart = false;
        church.consents.remove(luis);
        notFound();
        rejected("NOT_READY", () -> manageTies.propose("luis", "ana", TieKind.OTHER));
        assertThat(meet.need("luis")).contains(MeetFamilyUseCase.Need.CONSENT);
        church.consents.add(luis);
        church.adults.remove(luis);
        notFound();
        assertThat(meet.need("luis")).contains(MeetFamilyUseCase.Need.ADULT);
        church.outside.add(luis);
        notFound();
        assertThat(meet.need("luis")).contains(MeetFamilyUseCase.Need.VERIFICATION);
        assertThat(meet.need("ana")).isEmpty();
        church.hidden.add(ana);
        rejected("PERSON_NOT_FOUND", () -> manageTies.propose("ana", "eva", TieKind.OTHER));
    }

    @Test
    void whoIsBlockedDisappearsFromTheFamilyAndTheHome() {
        manageTies.propose("ana", "luis", TieKind.SIBLING);
        final UUID tie = relative("ana").id();
        live("ana", "luis");
        church.apart = true;
        assertThat(manageTies.list("ana")).isEmpty();
        rejected("NOT_FOUND", () -> manageTies.answer("luis", tie, true));
        assertThat(residents("ana")).extracting(ManageHomeUseCase.Resident::name).containsExactly("ana");
    }

    @Test
    void theNumberOfTiesHasALimitAndASimultaneousChangeIsTold() {
        ties.busy = true;
        rejected("FAMILY_CHANGED", () -> manageTies.propose("ana", "luis", TieKind.SIBLING));
        ties.busy = false;
        manageTies.propose("ana", "luis", TieKind.SIBLING);
        ties.busy = true;
        rejected("FAMILY_CHANGED", () -> manageTies.answer("luis", relative("luis").id(), true));
        ties.busy = false;
        for (int each = 1; each < Tie.MAX_PER_PERSON; each++) {
            church.add("p" + each);
            manageTies.propose("ana", "p" + each, TieKind.OTHER);
        }
        rejected("TOO_MANY", () -> manageTies.propose("ana", "eva", TieKind.OTHER));
    }

    @Test
    void everyoneEntersAHomeByThemselvesAndNobodyTakesOutAnotherAdult() {
        rejected("NOT_FOUND", () -> manageHome.invite("ana", "luis"));
        manageHome.open("ana", "Casa de Ana");
        rejected("ALREADY_THERE", () -> manageHome.open("ana", "Otra casa"));
        manageHome.invite("ana", "luis");
        rejected("ALREADY_THERE", () -> manageHome.invite("ana", "luis"));
        final ManageHomeUseCase.Invitation invitation = manageHome.view("luis").invitations().getFirst();
        assertThat(invitation.home()).isEqualTo("Casa de Ana");
        assertThat(invitation.by()).isEqualTo("ana");
        assertThat(manageHome.view("luis").home()).isEmpty();
        rejected("NOT_FOUND", () -> manageHome.answer("eva", invitation.id(), true));
        manageHome.answer("luis", invitation.id(), true);
        final ManageHomeUseCase.Resident seen = residents("ana").stream().filter(each -> !each.self()).findFirst()
                .orElseThrow();
        assertThat(seen.removable()).isFalse();
        rejected("NOT_FOUND", () -> manageHome.remove("ana", seen.id()));
        rejected("NOT_FOUND", () -> manageHome.remove("ana", UUID.randomUUID()));
        manageHome.remove("luis", invitation.id());
        assertThat(residents("ana")).hasSize(1);
        manageHome.remove("ana", residents("ana").getFirst().id());
        assertThat(homes.homes).isEmpty();
    }

    @Test
    void anInvitationCanBeRefusedTakenBackOrLateForAnotherHome() {
        manageHome.open("ana", "Casa de Ana");
        manageHome.open("eva", "Casa de Eva");
        manageHome.invite("ana", "luis");
        manageHome.invite("eva", "luis");
        final List<ManageHomeUseCase.Invitation> both = manageHome.view("luis").invitations();
        manageHome.answer("luis", both.getFirst().id(), true);
        rejected("ALREADY_THERE", () -> manageHome.answer("luis", both.getLast().id(), true));
        manageHome.answer("luis", both.getLast().id(), false);
        assertThat(manageHome.view("luis").invitations()).isEmpty();
        manageHome.invite("eva", "luis");
        manageHome.remove("eva", residents("eva").stream().filter(each -> !each.active()).findFirst().orElseThrow()
                .id());
        assertThat(manageHome.view("luis").invitations()).isEmpty();
    }

    @Test
    void aHomeHasALimit() {
        manageHome.open("ana", "Casa de Ana");
        for (int each = 1; each < Home.MAX_MEMBERS; each++) {
            church.add("p" + each);
            manageHome.invite("ana", "p" + each);
        }
        rejected("TOO_MANY", () -> manageHome.invite("ana", "luis"));
    }

    @Test
    void anAdultReadsAMinorOnlyAfterTheOfficeSeesTheDocument() {
        rejected("INVALID_FAMILY", () ->
                manageMinors.declare("ana", TieKind.PARENT, "Sofía Prueba", CHILD, false, 1));
        rejected("POLICY_CHANGED", () ->
                manageMinors.declare("ana", TieKind.PARENT, "Sofía Prueba", CHILD, true, 9));
        final UUID id = declare("ana");
        assertThat(manageMinors.list("ana").getFirst().record()).isEmpty();
        assertThat(manageMinors.list("luis")).isEmpty();
        manageHome.open("ana", "Casa de Ana");
        rejected("NOT_FOUND", () -> manageHome.bring("ana", id));
        assertThat(review.list("keeper")).hasSize(1);
        assertThat(review.review("keeper", id).similar()).isEmpty();
        rejected("INVALID_FAMILY", () -> review.confirm("keeper", id, null, "", 1, false));
        rejected("NOT_FOUND", () -> review.confirm("keeper", id, UUID.randomUUID(), "Registro civil", 1, false));
        rejected("FAMILY_CHANGED", () -> review.confirm("keeper", id, null, "Registro civil", 2, false));
        assertThat(church.records).isEmpty();
        review.confirm("keeper", id, null, "Registro civil", 1, false);
        assertThat(manageMinors.list("ana").getFirst().record().orElseThrow().legalName()).isEqualTo("Sofía Prueba");
        assertThat(review.list("keeper").getFirst().legalName()).isEqualTo("Sofía Prueba");
        assertThat(review.review("keeper", id).similar()).isEmpty();

        rejected("NOT_FOUND", () -> manageHome.bring("luis", id));
        manageHome.bring("ana", id);
        assertThat(residents("ana")).extracting(ManageHomeUseCase.Resident::name).containsExactly("ana", "Sofía");
        assertThat(minors.events).extracting(MinorEvent::action)
                .containsExactly(MinorEvent.Action.AUTHORIZED, MinorEvent.Action.CONFIRMED);

        // The day the minor is 18 nothing is left to see.
        church.records.clear();
        assertThat(manageMinors.list("ana")).isEmpty();
        assertThat(review.list("keeper")).isEmpty();
        assertThat(residents("ana")).hasSize(1);
        rejected("NOT_FOUND", () -> review.review("keeper", id));
    }

    @Test
    void bothParentsRepresentTheSameMinorWhoAppearsOnceAtHome() {
        final UUID first = declare("ana");
        review.confirm("keeper", first, null, "Registro civil", 1, false);
        final UUID second = declare("luis");
        review.confirm("keeper", second, church.records.keySet().iterator().next(), "Registro civil", 1, false);
        live("ana", "luis");
        manageHome.bring("ana", first);
        rejected("ALREADY_THERE", () -> manageHome.bring("luis", second));
        final ManageHomeUseCase.Resident seen = residents("luis").getLast();
        assertThat(seen.minorId()).isEqualTo(second);
        assertThat(seen.removable()).isFalse();
        assertThat(residents("ana").getLast().minorId()).isEqualTo(first);
        assertThat(residents("ana").getFirst().minorId()).isNull();
        manageHome.remove("ana", residents("ana").getFirst().id());
        manageHome.bring("luis", second);
        assertThat(residents("luis")).hasSize(2);
    }

    @Test
    void theOfficeRefusesOrEndsWithAReasonAndNeverItsOwnCase() {
        final UUID own = declare("keeper");
        assertThat(review.list("keeper").getFirst().self()).isTrue();
        rejected("OWN_CASE", () -> review.confirm("keeper", own, null, "Registro civil", 1, false));
        rejected("OWN_CASE", () -> review.end("keeper", own, "Registro civil"));
        manageMinors.withdraw("keeper", own);

        final UUID id = declare("ana");
        review.reject("keeper", id, "Falta el registro civil", 1);
        assertThat(manageMinors.list("ana").getFirst().minor().answer()).isEqualTo("Falta el registro civil");
        assertThat(review.list("keeper")).isEmpty();
        manageMinors.withdraw("ana", id);
        rejected("NOT_FOUND", () -> manageMinors.withdraw("ana", id));

        final UUID again = declare("ana");
        minors.busy = true;
        rejected("FAMILY_CHANGED", () -> review.reject("keeper", again, "Falta el registro", 1));
        minors.busy = false;
        final UUID known = church.register("Sofía Prueba", CHILD, "Ficha", ana, false);
        assertThat(review.review("keeper", again).similar()).hasSize(1);
        review.confirm("keeper", again, known, "Registro civil", 1, false);
        review.end("keeper", again, "El juez cambió la custodia");
        assertThat(manageMinors.list("ana")).isEmpty();
        assertThat(minors.events.getLast().action()).isEqualTo(MinorEvent.Action.ENDED_BY_OFFICE);
        assertThat(church.records).hasSize(1);
    }

    @Test
    void theNumberOfMinorsHasALimit() {
        for (int each = 0; each < Minor.MAX_PER_PERSON; each++) {
            declare("ana");
        }
        rejected("TOO_MANY", () -> declare("ana"));
    }

    @Test
    void withdrawingTheConsentErasesTheFamilyAndKeepsTheEvidence() {
        manageTies.propose("ana", "luis", TieKind.SIBLING);
        final UUID id = declare("ana");
        review.confirm("keeper", id, null, "Registro civil", 1, false);
        live("ana", "luis");
        manageHome.bring("ana", id);
        manageHome.invite("ana", "eva");
        erase.erase(ana);
        assertThat(manageTies.list("luis")).isEmpty();
        assertThat(residents("luis")).extracting(ManageHomeUseCase.Resident::name).containsExactly("luis");
        assertThat(manageHome.view("eva").invitations()).isEmpty();
        assertThat(minors.all).isEmpty();
        assertThat(minors.events.getLast().action()).isEqualTo(MinorEvent.Action.WITHDRAWN);
        assertThat(church.records).hasSize(1);
    }

    @Test
    void aCorrectionCountsOnlyWhenTheOtherOneAgrees() {
        final UUID tie = family("ana", "luis", TieKind.PARENT);
        assertThat(relative("ana").since()).isEqualTo(clock.instant());
        assertThat(relative("ana").change()).isNull();
        rejected("NOT_FOUND", () -> manageTies.correct("eva", tie, TieKind.SIBLING));
        manageTies.correct("ana", tie, TieKind.STEP_PARENT);
        assertThat(relative("ana").change()).isEqualTo(new ManageTiesUseCase.Change(TieKind.STEP_PARENT, true));
        assertThat(relative("luis").change()).isEqualTo(new ManageTiesUseCase.Change(TieKind.STEP_CHILD, false));
        assertThat(relative("luis").kind()).isEqualTo(TieKind.CHILD);
        assertThat(notices.all()).hasSize(2).last()
                .isEqualTo(new SentNotices.Sent(NoticeKind.FAMILY_ASKED, luis));
        rejected("FAMILY_CHANGED", () -> manageTies.answerCorrection("ana", tie, true));
        manageTies.answerCorrection("luis", tie, true);
        assertThat(relative("ana").kind()).isEqualTo(TieKind.STEP_PARENT);
        assertThat(relative("ana").change()).isNull();
        manageTies.correct("luis", tie, TieKind.OTHER);
        manageTies.answerCorrection("luis", tie, false);
        assertThat(relative("luis").kind()).isEqualTo(TieKind.STEP_CHILD);
        ties.busy = true;
        rejected("FAMILY_CHANGED", () -> manageTies.correct("luis", tie, TieKind.OTHER));
    }

    @Test
    void whatEndedIsReadOnlyByThoseWhoLivedItAndCanBeDeleted() {
        manageTies.end("ana", family("ana", "luis", TieKind.STEP_PARENT));
        live("ana", "luis");
        manageHome.rename("luis", "Casa nueva");
        rejected("INVALID_FAMILY", () -> manageHome.rename("luis", " "));
        rejected("NOT_FOUND", () -> manageHome.rename("eva", "Casa ajena"));
        assertThat(manageHome.view("ana").home().orElseThrow().since()).isEqualTo(clock.instant());
        manageHome.remove("luis", residents("luis").stream().filter(ManageHomeUseCase.Resident::self).findFirst()
                .orElseThrow().id());
        assertThat(history.list("luis")).extracting(ReadFamilyHistoryUseCase.Past::name)
                .containsExactlyInAnyOrder("ana", "Casa nueva");
        assertThat(history.list("ana")).singleElement().satisfies(past -> {
            assertThat(past.name()).isEqualTo("luis");
            assertThat(past.kind()).isEqualTo(TieKind.STEP_PARENT);
            assertThat(past.since()).isEqualTo(clock.instant());
        });
        assertThat(history.list("eva")).isEmpty();
        final UUID stay = homes.stays.keySet().iterator().next();
        final UUID tie = history.list("ana").getFirst().id();
        rejected("NOT_FOUND", () -> history.delete("ana", stay));
        rejected("NOT_FOUND", () -> history.delete("eva", tie));
        church.apart = true;
        assertThat(history.list("ana")).isEmpty();
        history.delete("luis", stay);
        history.delete("luis", tie);
        assertThat(ties.all).isEmpty();
        assertThat(homes.stays).isEmpty();
    }

    @Test
    void whatEndedIsForgottenAfterAYearAndARefusalWhenItNoLongerCounts() {
        manageTies.end("ana", family("ana", "luis", TieKind.SPOUSE));
        manageTies.propose("ana", "eva", TieKind.SIBLING);
        manageTies.answer("eva", relative("eva").id(), false);
        manageHome.open("ana", "Casa");
        manageHome.remove("ana", residents("ana").getFirst().id());
        assertThat(history.deleteOld()).isZero();
        assertThat(after(31).deleteOld()).isEqualTo(1);
        assertThat(after(364).list("ana")).hasSize(2);
        assertThat(after(366).list("ana")).isEmpty();
        assertThat(after(366).deleteOld()).isEqualTo(2);
    }

    @Test
    void withdrawingTheConsentErasesWhatEnded() {
        manageTies.end("ana", family("ana", "luis", TieKind.SPOUSE));
        manageHome.open("ana", "Casa");
        manageHome.remove("ana", residents("ana").getFirst().id());
        erase.erase(ana);
        assertThat(history.list("ana")).isEmpty();
        assertThat(history.list("luis")).isEmpty();
    }

    private ReadFamilyHistoryUseCase after(int days) {
        return new ReadFamilyHistoryUseCase(meet, ties, homes,
                Clock.offset(clock, Duration.ofDays(days)));
    }

    private UUID family(String one, String other, TieKind kind) {
        manageTies.propose(one, other, kind);
        final UUID id = relative(other).id();
        manageTies.answer(other, id, true);
        return id;
    }

    private void live(String owner, String guest) {
        manageHome.open(owner, "Casa de " + owner);
        manageHome.invite(owner, guest);
        manageHome.answer(guest, manageHome.view(guest).invitations().getFirst().id(), true);
    }

    private List<ManageHomeUseCase.Resident> residents(String subject) {
        return manageHome.view(subject).home().orElseThrow().residents();
    }

    private ManageTiesUseCase.Relative relative(String subject) {
        return manageTies.list(subject).getFirst();
    }

    private UUID declare(String subject) {
        manageMinors.declare(subject, TieKind.PARENT, "Sofía Prueba", CHILD, true, 1);
        return manageMinors.list(subject).getLast().minor().id();
    }

    private void notFound() {
        rejected("PERSON_NOT_FOUND", () -> manageTies.propose("ana", "luis", TieKind.OTHER));
    }

    private static void rejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static final class Direct implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }

    /** Everyone starts as a verified adult who lets the church keep their data. The code is the name. */
    private static final class Church
            implements People, Protection, Quotas, Consents, Safeguards, MinorRecords {
        private final Map<String, Identity> accounts = new LinkedHashMap<>();
        private final Set<UUID> consents = new HashSet<>();
        private final Set<UUID> adults = new HashSet<>();
        private final Set<UUID> outside = new HashSet<>();
        private final Set<UUID> hidden = new HashSet<>();
        private final Map<UUID, MinorRecord> records = new LinkedHashMap<>();
        private boolean apart;

        Church() {
            add("keeper");
        }

        UUID add(String name) {
            final UUID id = UUID.randomUUID();
            accounts.put(name, new Identity(id, name, name));
            consents.add(id);
            adults.add(id);
            return id;
        }

        @Override
        public Identity caller(String subject) {
            return accounts.get(subject);
        }

        @Override
        public Identity recordKeeper(String subject) {
            return accounts.get(subject);
        }

        @Override
        public List<Identity> findAll(Collection<UUID> ids) {
            return accounts.values().stream().filter(each -> ids.contains(each.id())).toList();
        }

        @Override
        public boolean isInCommunity(UUID id) {
            return !outside.contains(id);
        }

        @Override
        public Identity reporter(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Protector> protectors() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Protector protector(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Identity> findByCode(String code) {
            return Optional.ofNullable(accounts.get(code));
        }

        @Override
        public boolean isSuspended(UUID id) {
            return false;
        }

        @Override
        public void searchNearby(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void moveHome(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void exportRecords(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void offerService(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void askForCompany(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void askForTrip(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void askAssistant(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void share(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void signUpForEvent(String subject) {
        }

        @Override
        public void askGroup(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void askPrayer(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void searchTalents(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void askForContact(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void askFamily(String subject) {
            assertThat(accounts).containsKey(subject);
        }

        @Override
        public Set<Purpose> given(UUID id) {
            return consents.contains(id) ? Set.of(Purpose.PERSONAL_DATA) : Set.of();
        }

        @Override
        public Set<Purpose> givenUntilCommit(UUID id) {
            return given(id);
        }

        @Override
        public int policyVersion() {
            return 1;
        }

        @Override
        public boolean areApart(UUID one, UUID other) {
            return apart && !one.equals(other);
        }

        @Override
        public boolean isProfileHidden(UUID id) {
            return hidden.contains(id);
        }

        @Override
        public boolean isAdult(UUID id) {
            return adults.contains(id);
        }

        @Override
        public Optional<MinorRecord> find(UUID id) {
            return Optional.ofNullable(records.get(id));
        }

        @Override
        public List<MinorRecord> similar(String name, LocalDate birthDate, UUID readBy) {
            return records.values().stream().filter(each -> each.legalName().equals(name)).toList();
        }

        @Override
        public UUID register(String name, LocalDate birthDate, String support, UUID keeper, boolean anyway) {
            final UUID id = UUID.randomUUID();
            records.put(id, new MinorRecord(id, name, birthDate, null, null));
            return id;
        }
    }

    private static final class Ties implements TieRepository {
        private final Map<UUID, Tie> all = new LinkedHashMap<>();
        private boolean busy;

        @Override
        public boolean add(Tie tie) {
            return !busy && all.put(tie.id(), tie) == null;
        }

        @Override
        public boolean update(Tie tie, Tie before) {
            return !busy && all.replace(tie.id(), before, tie);
        }

        @Override
        public Optional<Tie> findById(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Tie> findOpen(UUID person) {
            return all.values().stream().filter(each -> each.isOpen() && each.involves(person)).toList();
        }

        @Override
        public List<Tie> findBetween(UUID one, UUID other) {
            return all.values().stream().filter(each -> each.involves(one) && each.involves(other)).toList();
        }

        @Override
        public List<Tie> findEnded(UUID person) {
            return all.values().stream().filter(each -> each.status() == TieStatus.ENDED && each.involves(person))
                    .toList();
        }

        @Override
        public void delete(UUID id) {
            all.remove(id);
        }

        @Override
        public int deleteOld(Instant endedBefore, Instant refusedBefore) {
            final int before = all.size();
            all.values().removeIf(each -> !each.isOpen() && each.decidedAt().isBefore(
                    each.status() == TieStatus.ENDED ? endedBefore : refusedBefore));
            return before - all.size();
        }

        @Override
        public void deleteAll(UUID person) {
            all.values().removeIf(each -> each.involves(person));
        }
    }

    private static final class Minors implements MinorRepository {
        private final Map<UUID, Minor> all = new LinkedHashMap<>();
        private final List<MinorEvent> events = new ArrayList<>();
        private boolean busy;

        @Override
        public void add(Minor minor) {
            all.put(minor.id(), minor);
        }

        @Override
        public boolean update(Minor minor) {
            return !busy && all.put(minor.id(), minor) != null;
        }

        @Override
        public void delete(UUID id) {
            all.remove(id);
        }

        @Override
        public Optional<Minor> findById(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Minor> findByRepresentative(UUID id) {
            return all.values().stream().filter(each -> each.representative().equals(id)).toList();
        }

        @Override
        public List<Minor> findAll(int limit) {
            return List.copyOf(all.values());
        }

        @Override
        public void record(MinorEvent event) {
            events.add(event);
        }
    }

    private static final class Homes implements HomeRepository {
        private final Map<UUID, Home> homes = new LinkedHashMap<>();
        private final Map<UUID, HomeMember> members = new LinkedHashMap<>();
        private final Map<UUID, HomeStay> stays = new LinkedHashMap<>();

        @Override
        public void rename(Home home) {
            homes.put(home.id(), home);
        }

        @Override
        public void keep(HomeStay stay) {
            stays.put(stay.id(), stay);
        }

        @Override
        public List<HomeStay> findStays(UUID accountId) {
            return stays.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public void deleteStay(UUID id) {
            stays.remove(id);
        }

        @Override
        public void deleteStays(UUID accountId) {
            stays.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteStaysBefore(Instant until) {
            final int before = stays.size();
            stays.values().removeIf(each -> each.until().isBefore(until));
            return before - stays.size();
        }

        @Override
        public Optional<Home> findById(UUID id) {
            return Optional.ofNullable(homes.get(id));
        }

        @Override
        public Optional<Home> lock(UUID id) {
            return findById(id);
        }

        @Override
        public void open(Home home) {
            homes.put(home.id(), home);
        }

        @Override
        public void deleteIfEmpty(UUID id) {
            if (findMembers(id).stream().noneMatch(each -> each.active() && each.accountId() != null)) {
                homes.remove(id);
                members.values().removeIf(each -> each.homeId().equals(id));
            }
        }

        @Override
        public boolean add(HomeMember member) {
            return findMembers(member.homeId()).stream().noneMatch(each ->
                    Objects.equals(each.accountId(), member.accountId())
                            && Objects.equals(each.minorId(), member.minorId()))
                    && members.put(member.id(), member) == null;
        }

        @Override
        public boolean activate(UUID id, Instant now) {
            final HomeMember each = members.get(id);
            return members.replace(id, new HomeMember(id, each.homeId(), each.accountId(), null, each.invitedBy(),
                    true, now)) != null;
        }

        @Override
        public void remove(UUID id) {
            members.remove(id);
        }

        @Override
        public void removeBroughtBy(UUID homeId, UUID accountId) {
            members.values().removeIf(each -> each.homeId().equals(homeId) && each.invitedBy().equals(accountId)
                    && (each.minorId() != null || !each.active()));
        }

        @Override
        public List<HomeMember> findMembers(UUID homeId) {
            return members.values().stream().filter(each -> each.homeId().equals(homeId)).toList();
        }

        @Override
        public List<HomeMember> findByAccount(UUID accountId) {
            return members.values().stream().filter(each -> accountId.equals(each.accountId())).toList();
        }

        @Override
        public Map<UUID, UUID> findHomes(Collection<UUID> accountIds) {
            return members.values().stream().filter(HomeMember::active)
                    .filter(each -> accountIds.contains(each.accountId()))
                    .collect(Collectors.toMap(HomeMember::accountId, HomeMember::homeId));
        }
    }
}
