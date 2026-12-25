package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.model.CommunityProfile.Visibility;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.gateways.DataRequestRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.ConsentEvent;
import com.koinonia.privacy.model.ConsentEvent.Origin;
import com.koinonia.privacy.model.ConsentStatus;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.gateways.ConsentRepository;
import com.koinonia.privacy.usecase.CheckConsentsUseCase;
import com.koinonia.privacy.usecase.DecidePrivacyUseCase;
import com.koinonia.privacy.usecase.ReadPolicyUseCase;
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
import org.junit.jupiter.api.Test;

/** Both modules together: what a person allows decides what happens to their data. */
class PersonalDataUseCasesTest {
    private static final LocalDate ADULT = LocalDate.of(1990, 5, 14);

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);
    private final FakePeople people = new FakePeople();
    private final Events events = new Events();
    private final List<Policy> policies = new ArrayList<>(List.of(policy(1)));
    private final Written written = new Written();
    private final Records records = new Records();
    private final Requests requests = new Requests();
    private final UnitOfWork direct = new Direct();
    private final CheckConsentsUseCase consents = new CheckConsentsUseCase(events, () -> policies);
    private final DecidePrivacyUseCase privacy = new DecidePrivacyUseCase(people, events, consents,
            List.of(new ErasePersonalDataUseCase(written)), direct, clock);
    private final ViewCommunityProfileUseCase profiles =
            new ViewCommunityProfileUseCase(people, consents, written, records, clock);
    private final ManageOwnDataUseCase own = new ManageOwnDataUseCase(people, consents, written, records, requests,
            profiles, direct, clock);
    private final KeepRecordsUseCase office =
            new KeepRecordsUseCase(people, consents, written, records, requests, direct, clock);
    private final UUID ana = people.add("ana").id();
    private final UUID secretary = people.add("secretary").id();

    @Test
    void dataIsKeptOnlyWithConsentAndErasedWhenItIsWithdrawn() {
        assertRejected("CONSENT_NEEDED", () -> own.save("ana", "3001234567", null, null, ADULT));
        accept(Purpose.PERSONAL_DATA, Purpose.CHURCH_CONTACT);
        own.save("ana", "3001234567", null, null, ADULT);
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
    void aNewPolicyStopsTheUseWithoutErasing() {
        accept(Purpose.PERSONAL_DATA);
        own.save("ana", "3001234567", null, null, ADULT);
        policies.add(policy(2, Purpose.PERSONAL_DATA));
        assertThat(new ReadPolicyUseCase(() -> policies).current().version()).isEqualTo(2);
        assertThat(office.view("secretary", ana).personal()).isEmpty();
        assertThat(own.view("ana").personal()).isPresent();
        assertRejected("CONSENT_NEEDED", () -> own.save("ana", null, null, null, null));
        policies.clear();
        assertRejected("POLICY_NOT_FOUND", () -> new ReadPolicyUseCase(() -> policies).current());
    }

    @Test
    void othersSeeAPersonOnlyAfterThatPersonDecides() {
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        accept(Purpose.PERSONAL_DATA);
        own.save("ana", null, "La Floresta", null, ADULT);
        assertThat(own.view("ana").community().visibility()).isEqualTo(Visibility.HIDDEN);
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        accept(Purpose.COMMUNITY_PROFILE);
        assertThat(profiles.find("secretary", ana).neighborhood()).isNull();
        accept(Purpose.COMMUNITY_NEIGHBORHOOD);
        assertThat(profiles.find("secretary", ana).neighborhood()).isEqualTo("La Floresta");

        people.outside.add(secretary);
        assertRejected("NOT_FOUND", () -> profiles.find("secretary", ana));
        assertRejected("NOT_FOUND", () -> profiles.find("ana", UUID.randomUUID()));
    }

    @Test
    void theOfficeKeepsTheRecordWithEvidenceAndNeverTheirOwn() {
        office.save("secretary", record(ana, ADULT, 0), "Acta de bautismo");
        assertThat(office.view("secretary", ana).history()).hasSize(1);
        assertThat(records.reads).hasSize(1);
        assertRejected("RECORD_CHANGED", () -> office.save("secretary", record(ana, ADULT, 0), "Otra vez"));
        office.save("secretary", record(ana, ADULT, 1), "Corrección");
        assertThat(own.view("ana").official().orElseThrow().version()).isEqualTo(2);
        assertRejected("OWN_RECORD", () -> office.save("secretary", record(secretary, ADULT, 0), "La mía"));
        assertRejected("NOT_FOUND", () -> office.view("secretary", UUID.randomUUID()));
        assertRejected("FORBIDDEN", () -> office.view("ana", secretary));
        assertRejected("FORBIDDEN", () -> office.save("ana", record(secretary, ADULT, 0), "Sin permiso"));
        assertRejected("FORBIDDEN", () -> office.openRequests("ana"));
    }

    @Test
    void aMinorKnownByTheChurchCannotSaveAnotherAge() {
        accept(Purpose.PERSONAL_DATA);
        office.save("secretary", record(ana, LocalDate.of(2012, 1, 1), 0), "Registro civil");
        assertRejected("UNDERAGE", () -> own.save("ana", null, null, null, ADULT));
        assertThat(written.byAccount).isEmpty();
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

    private void accept(Purpose... purposes) {
        for (final Purpose purpose : purposes) {
            privacy.decide("ana", purpose, true, 1, Origin.WEB);
        }
    }

    private static OfficialRecord record(UUID account, LocalDate birthDate, int version) {
        return new OfficialRecord(null, account, "Ana Prueba", birthDate, Membership.MEMBER, null, null, null,
                version);
    }

    private static Policy policy(int version, Purpose... renews) {
        return new Policy(version, "Política", "Texto", Instant.EPOCH, Set.of(renews));
    }

    private static void assertRejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(DomainException.class).extracting("code").isEqualTo(code);
    }

    private static final class Direct implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }

    private static final class FakePeople implements People {
        private final Map<String, Identity> known = new HashMap<>();
        private final List<UUID> outside = new ArrayList<>();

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
        public void save(UUID accountId, PersonalData data, Instant when) {
            byAccount.put(accountId, data);
        }

        @Override
        public void delete(UUID accountId) {
            byAccount.remove(accountId);
        }
    }

    private static final class Records implements OfficialRecordRepository {
        private final List<RecordChange> changes = new ArrayList<>();
        private final List<UUID> reads = new ArrayList<>();

        @Override
        public Optional<OfficialRecord> findByAccount(UUID accountId) {
            return changes.stream().map(RecordChange::result).filter(each -> accountId.equals(each.accountId()))
                    .reduce((older, newer) -> newer);
        }

        @Override
        public List<RecordChange> history(UUID recordId) {
            return changes.stream().filter(change -> change.result().id().equals(recordId)).toList().reversed();
        }

        @Override
        public boolean save(RecordChange change, int expectedVersion) {
            final int current = findByAccount(change.result().accountId()).map(OfficialRecord::version).orElse(0);
            return current == expectedVersion && changes.add(change);
        }

        @Override
        public void registerAccess(UUID accountId, UUID readBy, Instant when) {
            reads.add(accountId);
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
}
