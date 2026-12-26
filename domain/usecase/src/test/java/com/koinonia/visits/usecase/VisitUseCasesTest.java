package com.koinonia.visits.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.access.Visitors;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.HomeAddresses;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.visits.model.Visit;
import com.koinonia.visits.model.VisitEvent;
import com.koinonia.visits.model.VisitStatus;
import com.koinonia.visits.model.gateways.VisitRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VisitUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };

    private final Church church = new Church();
    private final Visits visits = new Visits();
    private final SentNotices notices = new SentNotices();
    private final ManageVisitsUseCase manage = new ManageVisitsUseCase(church, church, church, church, church, church,
            visits, notices, DIRECT, Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC));
    private UUID ana;
    private UUID leader;

    @BeforeEach
    void aSickPersonAndALeader() {
        ana = church.add("ana");
        leader = church.add("leader");
        church.leaders.add(leader);
        church.keepers.add(church.add("office"));
        church.lives(ana, null, "Calle Inventada 1", true);
    }

    @Test
    void goesFromAskingToTheVisit() {
        assertThat(manage.own("ana")).isEmpty();
        manage.ask("ana");
        final Visit asked = manage.list("office").getFirst().visit();
        assertThat(manage.own("ana").orElseThrow().visitor()).isNull();
        manage.assign("office", asked.id(), " leader ", 1);
        assertThat(notices.all()).containsExactly(new SentNotices.Sent(NoticeKind.VISIT_ASSIGNED, leader));
        assertThat(manage.own("ana").orElseThrow().visitor()).isEqualTo("leader");
        assertThat(manage.assigned("leader")).singleElement()
                .satisfies(each -> assertThat(each.name()).isEqualTo("Ana Prueba"));
        assertThat(manage.readAssigned("leader", asked.id()).address()).isEqualTo("Calle Inventada 1");
        manage.finish("leader", asked.id());
        rejected("NOT_FOUND", () -> manage.readAssigned("leader", asked.id()));
        rejected("NOT_FOUND", () -> manage.read("office", asked.id()));
        assertThat(visits.kinds()).containsExactly(VisitEvent.Kind.OPENED, VisitEvent.Kind.ASSIGNED,
                VisitEvent.Kind.READ, VisitEvent.Kind.DONE);
        manage.ask("ana");
        assertThat(manage.list("office")).hasSize(1);
    }

    @Test
    void whoLosesTheRoleOrTheVisitStopsReadingTheAddress() {
        final UUID id = assigned();
        church.leaders.remove(leader);
        rejected("NOT_FOUND", () -> manage.readAssigned("leader", id));
        assertThat(manage.assigned("leader")).isEmpty();
        church.leaders.add(leader);
        final UUID other = church.add("other");
        church.leaders.add(other);
        manage.assign("office", id, "other", 2);
        rejected("NOT_FOUND", () -> manage.readAssigned("leader", id));
        assertThat(manage.readAssigned("other", id).address()).isNotNull();
    }

    @Test
    void onlySomeoneWithARoleAndNotBlockedIsSent() {
        manage.ask("ana");
        final UUID id = manage.list("office").getFirst().visit().id();
        church.add("neighbour");
        for (final String code : new String[] {"neighbour", "nobody", null}) {
            rejected("CANNOT_VISIT", () -> manage.assign("office", id, code, 1));
        }
        church.leaders.add(ana);
        rejected("CANNOT_VISIT", () -> manage.assign("office", id, "ana", 1));
        church.apart = true;
        rejected("CANNOT_VISIT", () -> manage.assign("office", id, "leader", 1));
        church.apart = false;
        rejected("VISIT_CHANGED", () -> manage.assign("office", id, "leader", 9));
        visits.busy = true;
        rejected("VISIT_CHANGED", () -> manage.assign("office", id, "leader", 1));
    }

    @Test
    void onlyTheOfficeOrganizes() {
        final UUID id = assigned();
        rejected("FORBIDDEN", () -> manage.list("leader"));
        rejected("FORBIDDEN", () -> manage.read("leader", id));
        rejected("FORBIDDEN", () -> manage.assign("leader", id, "leader", 2));
        rejected("FORBIDDEN", () -> manage.close("leader", id, true, 2));
        rejected("FORBIDDEN", () -> manage.openFor("leader", UUID.randomUUID()));
        assertThat(manage.read("office", id).phone()).isEqualTo("+573001234567");
        manage.close("office", id, false, 2);
        assertThat(manage.own("ana")).isEmpty();
        rejected("NOT_FOUND", () -> manage.close("office", UUID.randomUUID(), false, 1));
    }

    @Test
    void needsConsentAnAddressAndAnAdult() {
        church.consents.clear();
        rejected("CONSENT_NEEDED", () -> manage.ask("ana"));
        church.consents.addAll(EnumSet.allOf(Purpose.class));
        church.lives(ana, null, null, true);
        rejected("ADDRESS_NEEDED", () -> manage.ask("ana"));
        church.lives(ana, null, "Calle Inventada 1", false);
        rejected("UNDERAGE", () -> manage.ask("ana"));
        rejected("ADDRESS_NEEDED", () -> manage.ask("leader"));
        final UUID record = UUID.randomUUID();
        rejected("NOT_FOUND", () -> manage.openFor("office", record));
        church.lives(null, record, "Carrera Inventada 2", true);
        manage.openFor("office", record);
        rejected("ALREADY_OPEN", () -> manage.openFor("office", record));
        assertThat(manage.list("office")).singleElement()
                .satisfies(each -> assertThat(each.visit().accountId()).isNull());
    }

    @Test
    void endsWhenThePersonChangesTheirMindOrErasesTheirData() {
        rejected("NOT_FOUND", () -> manage.withdraw("ana"));
        manage.ask("ana");
        manage.withdraw("ana");
        manage.ask("ana");
        manage.erase(ana);
        manage.erase(ana);
        assertThat(manage.list("office")).isEmpty();
        assertThat(visits.all.values()).hasSize(2).allMatch(each -> each.status() == VisitStatus.CANCELLED);
    }

    private UUID assigned() {
        manage.ask("ana");
        final UUID id = manage.list("office").getFirst().visit().id();
        manage.assign("office", id, "leader", 1);
        return id;
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    /** Everything that the other modules answer. The code of each person is their name. */
    private static final class Church
            implements People, Visitors, Protection, Consents, Safeguards, HomeAddresses {
        private final Map<String, Identity> bySubject = new HashMap<>();
        private final List<Resident> residents = new ArrayList<>();
        private final Set<UUID> leaders = new HashSet<>();
        private final Set<UUID> keepers = new HashSet<>();
        private final Set<Purpose> consents = EnumSet.allOf(Purpose.class);
        private boolean apart;

        UUID add(String subject) {
            final UUID id = UUID.randomUUID();
            bySubject.put(subject, new Identity(id, subject, subject));
            return id;
        }

        void lives(UUID account, UUID record, String address, boolean adult) {
            residents.addFirst(new Resident(account, record, "Ana Prueba", address, "+573001234567", adult));
        }

        @Override
        public Optional<Resident> find(UUID accountId, UUID recordId) {
            return residents.stream().filter(each -> accountId != null && accountId.equals(each.accountId())
                    || recordId != null && recordId.equals(each.recordId())).findFirst()
                    .or(() -> findAll(accountId == null ? List.of() : List.of(accountId)).stream().findFirst()
                            .map(each -> new Resident(each.id(), null, each.displayName(), null, null, true)));
        }

        @Override
        public boolean mayVisit(UUID accountId) {
            return leaders.contains(accountId);
        }

        @Override
        public Identity caller(String subject) {
            return bySubject.get(subject);
        }

        @Override
        public Identity recordKeeper(String subject) {
            if (!keepers.contains(caller(subject).id())) {
                throw new DomainException("FORBIDDEN", ErrorKind.FORBIDDEN, "No") {
                };
            }
            return caller(subject);
        }

        @Override
        public List<Identity> findAll(Collection<UUID> ids) {
            return bySubject.values().stream().filter(each -> ids.contains(each.id())).toList();
        }

        @Override
        public boolean isInCommunity(UUID id) {
            throw new UnsupportedOperationException();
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
            return Optional.ofNullable(bySubject.get(code));
        }

        @Override
        public boolean isSuspended(UUID accountId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Set<Purpose> given(UUID accountId) {
            return consents;
        }

        @Override
        public Set<Purpose> givenUntilCommit(UUID accountId) {
            return consents;
        }

        @Override
        public int policyVersion() {
            return 1;
        }

        @Override
        public boolean areApart(UUID one, UUID other) {
            return apart;
        }

        @Override
        public boolean isProfileHidden(UUID accountId) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class Visits implements VisitRepository {
        private final Map<UUID, Visit> all = new LinkedHashMap<>();
        private final List<VisitEvent> events = new ArrayList<>();
        private boolean busy;

        List<VisitEvent.Kind> kinds() {
            return events.stream().map(VisitEvent::kind).toList();
        }

        @Override
        public Optional<Visit> find(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Visit> findOpen() {
            return all.values().stream().filter(each -> each.status().isOpen()).toList();
        }

        @Override
        public Optional<Visit> findOpenOf(UUID accountId, UUID recordId) {
            return findOpen().stream().filter(each -> accountId != null && accountId.equals(each.accountId())
                    || recordId != null && recordId.equals(each.recordId())).findFirst();
        }

        @Override
        public List<Visit> findOpenFor(UUID visitorId) {
            return all.values().stream().filter(each -> each.isFor(visitorId)).toList();
        }

        @Override
        public boolean add(Visit visit) {
            return all.put(visit.id(), visit) == null;
        }

        @Override
        public boolean update(Visit visit) {
            if (!busy) {
                all.put(visit.id(), visit);
            }
            return !busy;
        }

        @Override
        public void log(VisitEvent event) {
            events.add(event);
        }
    }
}
