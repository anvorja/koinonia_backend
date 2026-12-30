package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.CommunityProfile.Visibility;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.DataRequestRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.ConsentEvent;
import com.koinonia.privacy.model.ConsentEvent.Origin;
import com.koinonia.privacy.model.ConsentStatus;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.gateways.ConsentRepository;
import com.koinonia.privacy.usecase.CheckConsentsUseCase;
import com.koinonia.privacy.usecase.DecidePrivacyUseCase;
import com.koinonia.privacy.usecase.EraseAccountDataUseCase;
import com.koinonia.privacy.usecase.ReadPolicyUseCase;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Both modules together: what a person allows decides what happens to their data. */
class PersonalDataUseCasesTest {
    private static final LocalDate ADULT = LocalDate.of(1990, 5, 14);

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);
    private final FakePeople people = new FakePeople();
    private final Events events = new Events();
    private final List<Policy> policies = new ArrayList<>(List.of(policy(1)));
    private final Written written = new Written();
    private final InMemoryRecords records = new InMemoryRecords();
    private final InMemoryDeclarations declarations = new InMemoryDeclarations();
    private final Requests requests = new Requests();
    private final SentNotices notices = new SentNotices();
    private final UnitOfWork direct = new Direct();
    private final CheckConsentsUseCase consents = new CheckConsentsUseCase(events, () -> policies);
    private final DecidePrivacyUseCase privacy = new DecidePrivacyUseCase(people, events, consents,
            List.of(new ErasePersonalDataUseCase(written, declarations)), direct, clock);
    private final Protected safeguards = new Protected();
    private final ViewCommunityProfileUseCase profiles =
            new ViewCommunityProfileUseCase(people, consents, safeguards, written, records, clock);
    private final ManageOwnDataUseCase own = new ManageOwnDataUseCase(people, consents, written, records, requests,
            profiles, direct, clock);
    private final KeepRecordsUseCase office =
            new KeepRecordsUseCase(people, consents, written, records, declarations, requests, notices, direct,
                    clock);
    private final KeepMinorsUseCase minors = new KeepMinorsUseCase(consents, written, records, clock);
    private final UUID ana = people.add("ana").id();
    private final UUID secretary = people.add("secretary").id();

    @Test
    void anErasedAccountLosesWhatEveryModuleKept() {
        final List<UUID> erased = new ArrayList<>();
        new EraseAccountDataUseCase(List.of(erased::add, erased::add)).eraseAccount(ana);
        assertThat(erased).containsExactly(ana, ana);
    }

    @Test
    void dataIsKeptOnlyWithConsentAndErasedWhenItIsWithdrawn() {
        assertRejected("CONSENT_NEEDED", () -> own.save("ana", "3001234567", null, null, ADULT, null));
        accept(Purpose.PERSONAL_DATA, Purpose.CHURCH_CONTACT);
        own.save("ana", "3001234567", null, null, ADULT, null);
        assertThat(events.locked).contains(ana);
        assertThat(office.view("secretary", ana).personal()).isPresent();
        assertThat(office.view("secretary", ana).mayContact()).isTrue();

        privacy.decide("ana", Purpose.PERSONAL_DATA, false, null, Origin.MOBILE);
        assertThat(written.byAccount).isEmpty();
        assertThat(privacy.view("ana").status(Purpose.CHURCH_CONTACT)).isEqualTo(ConsentStatus.WITHDRAWN);
        assertThat(events.stored).hasSize(4).last().satisfies(event -> {
            assertThat(event.origin()).isEqualTo(Origin.MOBILE);
            assertThat(event.policyVersion()).isEqualTo(1);
            assertThat(event.actorId()).isEqualTo(ana);
        });
    }

    @Test
    void theOfficeSeesWhatWasDeclaredWhileItWaits() {
        accept(Purpose.PERSONAL_DATA);
        final Declaration sent = Declaration.send(ana, new RecordFacts("Ana Prueba", ADULT, Membership.MEMBER, null,
                null, Baptism.CONFIRMED, null, null, null, null, null, null), null, null, null,
                LocalDate.of(2026, 12, 25), clock.instant());
        declarations.save(sent);
        assertThat(office.view("secretary", ana).declared()).contains(sent);
        declarations.save(sent.reject("Falta tu segundo apellido"));
        assertThat(office.view("secretary", ana).declared()).isEmpty();
    }

    @Test
    void theAgeComesFromTheRecordOrFromThePersonAndUnknownIsNotAdult() {
        assertThat(minors.isAdult(ana)).isFalse();
        accept(Purpose.PERSONAL_DATA);
        own.save("ana", null, null, null, ADULT, null);
        assertThat(minors.isAdult(ana)).isTrue();
        assertThat(consents.policyVersion()).isEqualTo(1);
        policies.add(policy(2, Purpose.PERSONAL_DATA));
        assertThat(minors.isAdult(ana)).isFalse();
        assertThat(consents.policyVersion()).isEqualTo(2);
        policies.clear();
        assertThat(consents.policyVersion()).isZero();
    }

    @Test
    void theRecordOfAMinorIsKeptWithoutAnAccountUntilTheyAreAdults() {
        final LocalDate child = LocalDate.of(2015, 3, 10);
        final UUID id = minors.register("Sofía Prueba Ejemplo", child, "Registro civil", secretary, false);
        assertThat(records.stored.get(id).accountId()).isNull();
        assertThat(minors.find(id).orElseThrow().birthDate()).isEqualTo(child);
        assertRejected("POSSIBLE_DUPLICATE", () ->
                minors.register("Sofia Prueba", child, "Registro civil", secretary, false));
        assertThat(minors.register("Sofia Prueba", child, "Registro civil", secretary, true)).isNotEqualTo(id);
        assertThat(minors.similar("Sofía Prueba", child, secretary)).hasSize(2);
        assertThat(records.reads).hasSize(2);
        assertThat(minors.similar("Otro Nombre", child, secretary)).isEmpty();
        final UUID adult = minors.register("Carlos Ejemplo", ADULT, "Registro civil", secretary, true);
        assertThat(minors.find(adult)).isEmpty();
        assertThat(minors.find(UUID.randomUUID())).isEmpty();
        records.busy = true;
        assertRejected("RECORD_CHANGED", () ->
                minors.register("Otra Persona", child, "Registro civil", secretary, true));
    }

    @Test
    void aNewPolicyStopsTheUseWithoutErasing() {
        accept(Purpose.PERSONAL_DATA);
        own.save("ana", "3001234567", null, null, ADULT, null);
        policies.add(policy(2, Purpose.PERSONAL_DATA));
        assertThat(new ReadPolicyUseCase(() -> policies).current().version()).isEqualTo(2);
        assertThat(office.view("secretary", ana).personal()).isEmpty();
        assertThat(own.view("ana").personal()).isPresent();
        assertRejected("CONSENT_NEEDED", () -> own.save("ana", null, null, null, null, null));
        policies.clear();
        assertRejected("POLICY_NOT_FOUND", () -> new ReadPolicyUseCase(() -> policies).current());
    }

    @Test
    void othersSeeAPersonOnlyAfterThatPersonDecides() {
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        accept(Purpose.PERSONAL_DATA);
        own.save("ana", null, "La Floresta", null, ADULT, null);
        assertThat(own.view("ana").community().visibility()).isEqualTo(Visibility.HIDDEN);
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        accept(Purpose.COMMUNITY_PROFILE);
        assertThat(profiles.find("secretary", ana).neighborhood()).isNull();
        accept(Purpose.COMMUNITY_NEIGHBORHOOD);
        assertThat(profiles.find("secretary", ana).neighborhood()).isEqualTo("La Floresta");

        safeguards.apart.add(secretary);
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        safeguards.apart.clear();
        safeguards.hidden.add(ana);
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        assertThat(own.view("ana").community().visibility()).isEqualTo(Visibility.WITHHELD);
        safeguards.hidden.clear();

        people.outside.add(secretary);
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        assertRejected("NOT_FOUND", () -> profiles.find("ana", UUID.randomUUID()));
    }

    @Test
    void theOfficeKeepsTheRecordWithEvidenceAndNeverTheirOwn() {
        office.save("secretary", ana, facts(ADULT), 0, "Acta de bautismo");
        assertThat(office.view("secretary", ana).history()).hasSize(1);
        assertThat(records.reads).hasSize(1);
        assertRejected("RECORD_CHANGED", () -> office.save("secretary", ana, facts(ADULT), 0, "Otra vez"));
        office.save("secretary", ana, facts(ADULT), 1, "Corrección");
        assertThat(own.view("ana").official().orElseThrow().version()).isEqualTo(2);
        assertRejected("OWN_RECORD", () -> office.save("secretary", secretary, facts(ADULT), 0, "La mía"));
        assertRejected("NOT_FOUND", () -> office.view("secretary", UUID.randomUUID()));
        assertRejected("FORBIDDEN", () -> office.view("ana", secretary));
        assertRejected("FORBIDDEN", () -> office.save("ana", secretary, facts(ADULT), 0, "Sin permiso"));
        assertRejected("FORBIDDEN", () -> office.openRequests("ana"));
    }

    @Test
    void aMinorKnownByTheChurchCannotSaveAnotherAge() {
        accept(Purpose.PERSONAL_DATA);
        office.save("secretary", ana, facts(LocalDate.of(2012, 1, 1)), 0, "Registro civil");
        assertRejected("UNDERAGE", () -> own.save("ana", null, null, null, ADULT, null));
        assertThat(written.byAccount).isEmpty();
    }

    @Test
    void thePersonIsToldWhenTheirRecordChangesAndWhenTheyAreAnswered() {
        final SentNotices.Sent changed = new SentNotices.Sent(NoticeKind.DATA_CHANGED, ana);
        office.save("secretary", ana, facts(ADULT), 0, "Acta de bautismo");
        assertThat(notices.all()).containsExactly(changed);
        office.save("secretary", ana, facts(ADULT), 1, "Lo mismo otra vez");
        assertRejected("RECORD_CHANGED", () -> office.save("secretary", ana, facts(ADULT.plusDays(1)), 1, "Tarde"));
        assertThat(notices.all()).hasSize(1);
        final UUID nobody = office.create("secretary", facts(ADULT.plusDays(9)), "Sin cuenta", true);
        office.saveRecord("secretary", nobody, facts(ADULT.plusDays(8)), 1, "Corrección");
        assertThat(notices.all()).hasSize(1);
        final DataRequest request = own.ask("ana", DataRequest.Kind.CORRECTION, "Mi fecha está mal");
        office.resolve("secretary", request.id(), false, "El acta dice otra cosa");
        assertThat(notices.all()).containsExactly(changed, new SentNotices.Sent(NoticeKind.DATA_ANSWERED, ana));
        requests.answeredMeanwhile = true;
        final DataRequest late = own.ask("ana", DataRequest.Kind.CORRECTION, "Mi nombre");
        assertRejected("REQUEST_ALREADY_RESOLVED", () -> office.resolve("secretary", late.id(), true, "Aceptada"));
        assertThat(notices.all()).hasSize(2);
    }

    @Test
    void aRequestIsAnsweredBySomeoneElse() {
        final DataRequest request = own.ask("ana", DataRequest.Kind.CORRECTION, "Mi fecha está mal");
        own.ask("ana", DataRequest.Kind.DELETION, "Borren mis datos");
        own.ask("ana", DataRequest.Kind.CORRECTION, "Mi nombre");
        assertRejected("TOO_MANY_OPEN_REQUESTS",
                () -> own.ask("ana", DataRequest.Kind.CORRECTION, "Una más"));
        assertThat(office.openRequests("secretary")).hasSize(3)
                .allSatisfy(open -> assertThat(open.author().id()).isEqualTo(ana));
        assertRejected("FORBIDDEN", () -> office.resolve("ana", request.id(), true, "Me la acepto"));
        office.resolve("secretary", request.id(), true, "Corregida");
        assertThat(own.view("ana").requests()).filteredOn(each -> each.answer() != null).hasSize(1);
        assertRejected("REQUEST_ALREADY_RESOLVED",
                () -> office.resolve("secretary", request.id(), false, "Siempre no"));
        final DataRequest mine = own.ask("secretary", DataRequest.Kind.CORRECTION, "Mi propia ficha");
        assertRejected("OWN_RECORD", () -> office.resolve("secretary", mine.id(), true, "Aceptada"));
        requests.answeredMeanwhile = true;
        assertRejected("REQUEST_ALREADY_RESOLVED",
                () -> office.resolve("secretary", requests.findOpen(1).getFirst().id(), true, "Aceptada"));
        assertRejected("NOT_FOUND", () -> office.resolve("secretary", UUID.randomUUID(), true, "Aceptada"));
    }

    @Test
    void aPersonReviewsWhatTheChurchRegistered() {
        assertRejected("NOT_FOUND", () -> own.updateRecord("ana", null, null, 0));
        office.save("secretary", ana, facts(ADULT), 0, "Registro inicial");
        assertThat(own.view("ana").official().orElseThrow().reviewed()).isFalse();
        own.updateRecord("ana", null, null, 1);
        assertThat(own.view("ana").official().orElseThrow()).satisfies(same -> {
            assertThat(same.reviewed()).isTrue();
            assertThat(same.version()).isEqualTo(1);
        });
        own.updateRecord("ana", "Laureles", "Docente", 1);
        assertThat(own.view("ana").official().orElseThrow().facts().occupation()).isEqualTo("Docente");
        assertThat(office.view("secretary", ana).history().getFirst().changedBy()).isEqualTo(ana);
        assertRejected("RECORD_CHANGED", () -> own.updateRecord("ana", "Belén", "Docente", 1));
        records.busy = true;
        assertRejected("RECORD_CHANGED", () -> own.updateRecord("ana", "Belén", "Docente", 2));
    }

    @Test
    void theOfficeRegistersSomeoneWithoutAnAccount() {
        final UUID id = office.create("secretary", facts(ADULT), "Formulario", false);
        assertRejected("POSSIBLE_DUPLICATE", () -> office.create("secretary", facts(ADULT), "Otra", false));
        office.create("secretary", facts(ADULT), "Es otra persona", true);
        assertThat(office.search("secretary", " ana ", -1).total()).isEqualTo(2);
        assertThat(office.search("secretary", null, 0).page()).hasSize(2);
        assertRejected("FORBIDDEN", () -> office.search("ana", "", 0));
        office.saveRecord("secretary", id, facts(ADULT.plusDays(1)), 1, "Corrección");
        assertThat(office.viewRecord("secretary", id)).satisfies(file -> {
            assertThat(file.person()).isEmpty();
            assertThat(file.history()).hasSize(2);
        });
        assertRejected("NOT_FOUND", () -> office.viewRecord("secretary", UUID.randomUUID()));
        assertRejected("NOT_FOUND",
                () -> office.saveRecord("secretary", UUID.randomUUID(), facts(ADULT), 1, "Nadie"));
    }

    private void accept(Purpose... purposes) {
        for (final Purpose purpose : purposes) {
            privacy.decide("ana", purpose, true, 1, Origin.WEB);
        }
    }

    static RecordFacts facts(LocalDate birthDate) {
        return new RecordFacts("Ana Prueba", birthDate, Membership.MEMBER, null, null, null, null, null, null, null,
                null, null);
    }

    private static Policy policy(int version, Purpose... renews) {
        return new Policy(version, "Política", "Texto", Instant.EPOCH, Set.of(renews));
    }

    private static void assertRejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(DomainException.class).extracting("code").isEqualTo(code);
    }

    static final class Direct implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }

    static final class FakePeople implements People {
        private final Map<String, Identity> known = new HashMap<>();
        private final List<UUID> outside = new ArrayList<>();

        List<UUID> outside() {
            return outside;
        }

        Identity add(String subject) {
            known.put(subject, new Identity(UUID.randomUUID(), subject, "CODE"));
            return known.get(subject);
        }

        @Override
        public Identity caller(String subject) {
            return known.get(subject);
        }

        @Override
        public Identity recordKeeper(String subject) {
            if (!"secretary".equals(subject)) {
                throw new Forbidden();
            }
            return caller(subject);
        }

        @Override
        public List<Identity> findAll(Collection<UUID> ids) {
            return known.values().stream().filter(person -> ids.contains(person.id())).toList();
        }

        @Override
        public boolean isInCommunity(UUID accountId) {
            return !outside.contains(accountId);
        }
    }

    private static final class Forbidden extends DomainException {
        Forbidden() {
            super("FORBIDDEN", ErrorKind.FORBIDDEN, "No");
        }
    }

    private static final class Events implements ConsentRepository {
        private final List<ConsentEvent> stored = new ArrayList<>();
        private final List<UUID> locked = new ArrayList<>();

        @Override
        public void lock(UUID accountId) {
            locked.add(accountId);
        }

        @Override
        public List<ConsentEvent> findAll(UUID accountId) {
            return stored.stream().filter(event -> event.accountId().equals(accountId)).toList();
        }

        @Override
        public void add(ConsentEvent event) {
            stored.add(event);
        }
    }

    private static final class Written implements PersonalDataRepository {
        private final Map<UUID, PersonalData> byAccount = new HashMap<>();

        @Override
        public Optional<PersonalData> find(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public Map<UUID, String> findNeighborhoods(Collection<UUID> accountIds) {
            return byAccount.entrySet().stream()
                    .filter(each -> accountIds.contains(each.getKey()) && each.getValue().neighborhood() != null)
                    .collect(Collectors.toMap(Map.Entry::getKey, each -> each.getValue().neighborhood()));
        }

        @Override
        public void save(UUID accountId, PersonalData data, Instant when) {
            byAccount.put(accountId, data);
        }

        @Override
        public void delete(UUID accountId) {
            byAccount.remove(accountId);
        }
    }

    private static final class Requests implements DataRequestRepository {
        private final Map<UUID, DataRequest> stored = new HashMap<>();
        private boolean answeredMeanwhile;

        @Override
        public List<DataRequest> findByAccount(UUID accountId, int limit) {
            return stored.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public List<DataRequest> findOpen(int limit) {
            return stored.values().stream().filter(each -> each.status() == DataRequest.Status.OPEN)
                    .filter(each -> !"Mi propia ficha".equals(each.message())).toList();
        }

        @Override
        public Optional<DataRequest> findById(UUID id) {
            return Optional.ofNullable(stored.get(id));
        }

        @Override
        public void add(DataRequest request) {
            stored.put(request.id(), request);
        }

        @Override
        public boolean resolve(DataRequest request, UUID resolvedBy) {
            return !answeredMeanwhile && stored.put(request.id(), request) != null;
        }
    }

    private static final class Protected implements Safeguards {
        private final List<UUID> apart = new ArrayList<>();
        private final List<UUID> hidden = new ArrayList<>();

        @Override
        public boolean areApart(UUID one, UUID other) {
            return apart.contains(one) || apart.contains(other);
        }

        @Override
        public boolean isProfileHidden(UUID accountId) {
            return hidden.contains(accountId);
        }
    }
}
