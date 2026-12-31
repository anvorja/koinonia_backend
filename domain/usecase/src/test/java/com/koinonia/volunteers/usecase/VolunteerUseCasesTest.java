package com.koinonia.volunteers.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.MinistryLeaders;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Quotas;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.ServiceFigures;
import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.VolunteerEvent;
import com.koinonia.volunteers.model.gateways.CandidacyRepository;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import com.koinonia.volunteers.model.gateways.OpportunityRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VolunteerUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final String LINK = "https://chat.whatsapp.com/ABCDEF123456";
    private static final String BASIS = "Entrevista y referencias";
    private static final UUID KIDS = UUID.randomUUID();
    private static final UUID MUSIC = UUID.randomUUID();

    private final Map<String, UUID> ids = new LinkedHashMap<>();
    private final Set<UUID> outside = new HashSet<>();
    private final Set<UUID> silent = new HashSet<>();
    private final Set<UUID> minors = new HashSet<>();
    private final Set<Set<UUID>> apart = new HashSet<>();
    private final Quotas quotas = mock(Quotas.class);
    private final Leaders leaders = new Leaders();
    private final Services services = new Services();
    private final Offers offers = new Offers();
    private final Clearances clearances = new Clearances();
    private final SentNotices notices = new SentNotices();
    private final Moment clock = new Moment();
    private EnterServiceUseCase enter;
    private OfferServiceUseCase offer;
    private OrganizeServiceUseCase organize;
    private ClearVolunteersUseCase clear;
    private EraseServiceUseCase erase;

    @BeforeEach
    void aChurchWithTwoMinistries() {
        List.of("ana", "beto", "carla", "leader", "pastor", "other").forEach(each -> ids.put(each, UUID.randomUUID()));
        final People people = mock(People.class);
        when(people.caller(anyString())).thenAnswer(call -> identity(call.getArgument(0)));
        when(people.isInCommunity(any())).thenAnswer(call -> !outside.contains(call.<UUID>getArgument(0)));
        when(people.mayLook(anyString())).thenAnswer(call ->
                !outside.contains(identity(call.getArgument(0)).id()));
        when(people.findAll(any())).thenAnswer(call -> ids.keySet().stream().map(this::identity)
                .filter(each -> call.<Collection<UUID>>getArgument(0).contains(each.id())).toList());
        final Protection protection = mock(Protection.class);
        when(protection.findByCode(anyString())).thenAnswer(call -> Optional.of(call.<String>getArgument(0))
                .filter(ids::containsKey).map(this::identity));
        final Consents consents = mock(Consents.class);
        when(consents.given(any())).thenAnswer(call -> consent(call.getArgument(0)));
        when(consents.givenUntilCommit(any())).thenAnswer(call -> consent(call.getArgument(0)));
        final Safeguards safeguards = mock(Safeguards.class);
        when(safeguards.areApart(any(), any()))
                .thenAnswer(call -> apart.contains(Set.of(call.<UUID>getArgument(0), call.<UUID>getArgument(1))));
        final MinorRecords records = mock(MinorRecords.class);
        when(records.isAdult(any())).thenAnswer(call -> !minors.contains(call.<UUID>getArgument(0)));
        enter = new EnterServiceUseCase(people, protection, consents, safeguards, records);
        offer = new OfferServiceUseCase(enter, leaders, quotas, services, offers, clearances, notices, DIRECT, clock);
        organize = new OrganizeServiceUseCase(enter, leaders, services, offers, clearances, notices, DIRECT, clock);
        clear = new ClearVolunteersUseCase(enter, leaders, services, offers, clearances, notices, DIRECT, clock);
        erase = new EraseServiceUseCase(services, offers, clearances, leaders, clock);
        leaders.open.put(KIDS, new MinistryLeaders.Led("Niños", List.of(identity("leader"))));
        leaders.open.put(MUSIC, new MinistryLeaders.Led("Alabanza", List.of()));
    }

    @Test
    void onlyVerifiedAdultsWithConsentOfferThemselves() {
        final UUID id = publish(Risk.NONE, 2);
        outside.add(ids.get("ana"));
        refused("COMMUNITY_ONLY", () -> offer.board("ana"));
        outside.clear();
        silent.add(ids.get("ana"));
        assertThat(offer.board("ana").need()).isEqualTo(EnterServiceUseCase.Need.CONSENT);
        refused("NOT_READY", () -> offer.offer("ana", id, null));
        silent.clear();
        minors.add(ids.get("ana"));
        assertThat(offer.board("ana").need()).isEqualTo(EnterServiceUseCase.Need.ADULT);
        refused("NOT_READY", () -> offer.offer("ana", id, null));
        minors.clear();
        offer.offer("ana", id, "Hola");
        verify(quotas).offerService("ana");
        assertThat(told(NoticeKind.SERVICE_OFFERED)).containsExactly(ids.get("leader"));
        assertThat(told(NoticeKind.CLEARANCE_WAITING)).isEmpty();
    }

    @Test
    void theFiguresCountWhatIsNeededAndNotWho() {
        final CountServiceUseCase count = new CountServiceUseCase(leaders, services, offers, clock);
        final UUID id = publish(Risk.NONE, 3);
        publish(Risk.NONE, 2);
        assertThat(count.open()).isEqualTo(new ServiceFigures.Count(2, 5, 2, 0));
        offer.offer("ana", id, null);
        assertThat(count.open()).isEqualTo(new ServiceFigures.Count(2, 5, 1, 1));
        organize.answer("leader", id, ids.get("ana"), true);
        assertThat(count.open()).isEqualTo(new ServiceFigures.Count(2, 4, 1, 0));
        leaders.open.clear();
        assertThat(count.open()).isEqualTo(new ServiceFigures.Count(0, 0, 0, 0));
    }

    @Test
    void aLeaderOrganizesOnlyTheirMinistry() {
        refused("FORBIDDEN", () -> organize.desk("ana"));
        refused("NOT_FOUND", () -> organize.publish("leader", MUSIC, Risk.NONE, details(2, "Sede")));
        final UUID music = organize.publish("pastor", MUSIC, Risk.NONE, details(2, "Sede"));
        refused("NOT_FOUND", () -> organize.edit("leader", music, details(2, "Sede"), 1));
        refused("NOT_FOUND", () -> organize.people("leader", music));
        refused("NOT_FOUND", () -> organize.close("leader", music, 1));
        final UUID kids = publish(Risk.NONE, 2);
        assertThat(organize.desk("leader").services()).extracting(each -> each.opportunity().id())
                .containsExactly(kids);
        assertThat(organize.desk("pastor").services()).hasSize(2);
        assertThat(organize.desk("pastor").ministries()).extracting(OrganizeServiceUseCase.Ministry::name)
                .containsExactly("Alabanza", "Niños");
        // Without a leader, the pastors are told.
        offer.offer("ana", music, null);
        assertThat(told(NoticeKind.SERVICE_OFFERED)).containsExactly(ids.get("pastor"));
        for (int number = 1; number < Opportunity.MAX_OPEN; number++) {
            publish(Risk.NONE, 1);
        }
        refused("TOO_MANY_SERVICES", () -> publish(Risk.NONE, 1));
    }

    @Test
    void theLastPlaceIsGivenOnceAndTheWhatsAppGroupIsForThoseWhoServe() {
        final UUID id = publish(Risk.NONE, 1);
        offer.offer("ana", id, "Hola");
        offer.offer("beto", id, null);
        refused("ASK_LATER", () -> offer.offer("ana", id, null));
        refused("INVALID_SERVICE", () -> offer.offer("leader", id, null));
        assertThat(card("ana", id).chat()).isNull();
        assertThat(card("ana", id).status()).isEqualTo(Candidacy.Status.ASKED);
        assertThat(organize.desk("leader").services().getFirst().waiting()).isEqualTo(2);
        assertThat(organize.people("leader", id)).extracting(each -> each.candidacy().message())
                .containsExactly("Hola", null);
        refused("NOT_FOUND", () -> organize.answer("leader", id, ids.get("carla"), true));
        organize.answer("leader", id, ids.get("ana"), true);
        refused("SERVICE_FULL", () -> organize.answer("leader", id, ids.get("beto"), true));
        refused("SERVICE_FULL", () -> offer.offer("carla", id, null));
        assertThat(card("ana", id).chat()).isEqualTo(LINK);
        assertThat(card("beto", id).chat()).isNull();
        assertThat(card("carla", id).spots()).isZero();
        organize.answer("leader", id, ids.get("beto"), false);
        assertThat(told(NoticeKind.SERVICE_CHANGED)).containsExactly(ids.get("ana"), ids.get("beto"));

        organize.dismiss("leader", id, ids.get("ana"));
        assertThat(card("ana", id).chat()).isNull();
        refused("SERVICE_CHANGED", () -> organize.dismiss("leader", id, ids.get("ana")));
        refused("NOT_FOUND", () -> organize.dismiss("leader", id, ids.get("carla")));
        clock.pass(Duration.ofDays(31));
        assertThat(erase.deleteOld()).isEqualTo(2);
        refused("SERVICE_OVER", () -> offer.offer("ana", id, null));
        assertThat(offer.board("ana").services()).isEmpty();
    }

    @Test
    void beingAMemberIsNotEnoughForADelicateTask() {
        final UUID id = publish(Risk.MINORS, 3);
        offer.offer("ana", id, null);
        assertThat(told(NoticeKind.CLEARANCE_WAITING)).containsExactly(ids.get("pastor"));
        assertThat(organize.people("leader", id).getFirst().cleared()).isFalse();
        refused("NOT_CLEARED", () -> organize.answer("leader", id, ids.get("ana"), true));
        refused("NOT_CLEARED", () -> organize.answer("pastor", id, ids.get("ana"), true));
        refused("FORBIDDEN", () -> clear.desk("leader"));
        refused("FORBIDDEN", () -> clear.clear("leader", "ana", Risk.MINORS, BASIS, TODAY));
        final ClearVolunteersUseCase.Waiting waiting = clear.desk("pastor").waiting().getFirst();
        assertThat(waiting.person().id()).isEqualTo(ids.get("ana"));
        assertThat(waiting.ministry()).isEqualTo("Niños");
        assertThat(waiting.own()).isFalse();
        refused("PERSON_NOT_FOUND", () -> clear.clear("pastor", "nadie", Risk.MINORS, BASIS, TODAY));
        refused("PERSON_NOT_FOUND", () -> clear.clear("pastor", null, Risk.MINORS, BASIS, TODAY));
        refused("OWN_CLEARANCE", () -> clear.clear("pastor", "pastor", Risk.MINORS, BASIS, TODAY));
        // One kind does not open another.
        clear.clear("pastor", " ana ", Risk.MONEY, BASIS, TODAY.plusDays(5));
        refused("NOT_CLEARED", () -> organize.answer("leader", id, ids.get("ana"), true));
        clear.clear("pastor", "ana", Risk.MINORS, BASIS, TODAY.plusDays(5));
        assertThat(clear.desk("pastor").waiting()).isEmpty();
        assertThat(clear.desk("pastor").cleared()).hasSize(2).allMatch(ClearVolunteersUseCase.Cleared::current);
        assertThat(card("ana", id).cleared()).isTrue();
        assertThat(offer.board("ana").cleared()).hasSize(2);
        organize.answer("leader", id, ids.get("ana"), true);
        offer.offer("beto", id, null);
        clear.clear("pastor", "beto", Risk.MINORS, BASIS, TODAY);
        clock.pass(Duration.ofDays(1));
        refused("NOT_CLEARED", () -> organize.answer("leader", id, ids.get("beto"), true));
        assertThat(clear.desk("pastor").waiting()).extracting(each -> each.person().id())
                .containsExactly(ids.get("beto"));

        clear.revoke("pastor", ids.get("ana"), "MINORS");
        assertThat(offers.find(id, ids.get("ana")).orElseThrow().isAssigned()).isFalse();
        assertThat(told(NoticeKind.SERVICE_LEFT)).containsExactly(ids.get("leader"));
        refused("PERSON_NOT_FOUND", () -> clear.revoke("pastor", ids.get("ana"), "MINORS"));
        refused("NOT_FOUND", () -> clear.revoke("pastor", ids.get("ana"), "x"));
        assertThat(services.kinds()).contains(VolunteerEvent.Kind.CLEARED, VolunteerEvent.Kind.CLEARANCE_REVOKED,
                VolunteerEvent.Kind.ASSIGNED, VolunteerEvent.Kind.DISMISSED);
    }

    @Test
    void whoClearsIsNeverTheOneWhoOffered() {
        final UUID id = publish(Risk.MINORS, 3);
        offer.offer("pastor", id, null);
        assertThat(told(NoticeKind.CLEARANCE_WAITING)).isEmpty();
        assertThat(clear.desk("pastor").waiting().getFirst().own()).isTrue();
        final UUID plain = publish(Risk.NONE, 3);
        offer.offer("pastor", plain, null);
        refused("INVALID_SERVICE", () -> organize.answer("pastor", plain, ids.get("pastor"), true));
        organize.answer("leader", plain, ids.get("pastor"), true);
    }

    @Test
    void aBlockHidesTheServiceAndStopsTheAnswer() {
        final UUID id = publish(Risk.NONE, 2);
        offer.offer("ana", id, null);
        apart.add(Set.of(ids.get("ana"), ids.get("leader")));
        assertThat(offer.board("ana").services()).isEmpty();
        refused("NOT_READY", () -> organize.answer("leader", id, ids.get("ana"), true));
        apart.clear();
        silent.add(ids.get("ana"));
        refused("NOT_READY", () -> organize.answer("leader", id, ids.get("ana"), true));
        silent.clear();
        outside.add(ids.get("ana"));
        refused("NOT_READY", () -> organize.answer("leader", id, ids.get("ana"), true));
        apart.add(Set.of(ids.get("beto"), ids.get("leader")));
        refused("NOT_FOUND", () -> offer.offer("beto", id, null));
        refused("NOT_FOUND", () -> offer.offer("beto", UUID.randomUUID(), null));
    }

    @Test
    void thoseWhoServeKnowWhenItChangesAndTheOthersWhenItEnds() {
        final UUID id = publish(Risk.NONE, 3);
        List.of("ana", "beto").forEach(each -> offer.offer(each, id, null));
        organize.answer("leader", id, ids.get("ana"), true);
        final int before = told(NoticeKind.SERVICE_CHANGED).size();
        organize.edit("leader", id, details(2, "Sede"), 1);
        assertThat(told(NoticeKind.SERVICE_CHANGED)).hasSize(before);
        organize.edit("leader", id, details(2, "Salón 2"), 2);
        assertThat(told(NoticeKind.SERVICE_CHANGED)).hasSize(before + 1).last().isEqualTo(ids.get("ana"));
        refused("SERVICE_CHANGED", () -> organize.edit("leader", id, details(2, "Sede"), 2));
        services.busy = true;
        refused("SERVICE_CHANGED", () -> organize.edit("leader", id, details(2, "Sede"), 3));
        services.busy = false;
        organize.close("leader", id, 3);
        assertThat(told(NoticeKind.SERVICE_CHANGED)).hasSize(before + 2).last().isEqualTo(ids.get("beto"));
        assertThat(card("ana", id).chat()).isNull();
        assertThat(card("ana", id).receives()).isFalse();
        refused("SERVICE_OVER", () -> organize.answer("leader", id, ids.get("beto"), true));
        offer.leave("ana", id);
        assertThat(told(NoticeKind.SERVICE_LEFT)).isEmpty();

        final UUID cancelled = publish(Risk.NONE, 3);
        List.of("ana", "beto").forEach(each -> offer.offer(each, cancelled, null));
        organize.answer("leader", cancelled, ids.get("ana"), true);
        final int sent = told(NoticeKind.SERVICE_CHANGED).size();
        organize.cancel("leader", cancelled, "Se aplazó", 1);
        assertThat(told(NoticeKind.SERVICE_CHANGED)).hasSize(sent + 2);
    }

    @Test
    void someoneLeavesAndTheirDataIsForgotten() {
        final UUID id = publish(Risk.NONE, 3);
        offer.leave("ana", id);
        offer.leave("ana", UUID.randomUUID());
        offer.offer("ana", id, null);
        offer.leave("ana", id);
        assertThat(told(NoticeKind.SERVICE_LEFT)).isEmpty();
        offer.offer("ana", id, null);
        organize.answer("leader", id, ids.get("ana"), true);
        offer.leave("ana", id);
        assertThat(told(NoticeKind.SERVICE_LEFT)).containsExactly(ids.get("leader"));
        offer.offer("beto", id, null);
        clear.clear("pastor", "beto", Risk.MONEY, BASIS, TODAY);
        erase.erase(ids.get("beto"));
        assertThat(offers.all).isEmpty();
        assertThat(clearances.findAll()).isEmpty();
        leaders.open.remove(KIDS);
        assertThat(offer.board("ana").services()).isEmpty();
        assertThat(erase.deleteOld()).isOne();
        assertThat(services.all).isEmpty();
    }

    private UUID publish(Risk risk, int capacity) {
        return organize.publish("leader", KIDS, risk, details(capacity, "Sede"));
    }

    private static Opportunity.Details details(int capacity, String place) {
        return new Opportunity.Details("Acompañar", "Acompañar la clase", null, "Domingos a las 9", place, capacity,
                TODAY.plusDays(20), LINK);
    }

    private OfferServiceUseCase.Card card(String subject, UUID id) {
        return offer.board(subject).services().stream().filter(each -> each.opportunity().id().equals(id)).findFirst()
                .orElseThrow();
    }

    private Identity identity(String subject) {
        return new Identity(ids.get(subject), subject, subject);
    }

    private Set<Purpose> consent(UUID account) {
        return silent.contains(account) ? Set.of() : Set.of(Purpose.PERSONAL_DATA);
    }

    private List<UUID> told(NoticeKind kind) {
        return notices.all().stream().filter(each -> each.kind() == kind).map(SentNotices.Sent::accountId).toList();
    }

    private static void refused(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                failure -> assertThat(failure.getCode()).isEqualTo(code));
    }

    private static final class Moment extends Clock {
        private Instant now = Instant.parse("2026-12-29T15:00:00Z");

        void pass(Duration time) {
            now = now.plus(time);
        }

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
    }

    private final class Leaders implements MinistryLeaders {
        private final Map<UUID, Led> open = new HashMap<>();

        @Override
        public Map<UUID, Led> ministries() {
            return Map.copyOf(open);
        }

        @Override
        public Organizer organizer(String subject) {
            return switch (subject) {
                case "pastor" -> new Organizer(ids.get(subject), ministries());
                case "leader" -> new Organizer(ids.get(subject), Map.of(KIDS, open.get(KIDS)));
                default -> throw forbidden();
            };
        }

        @Override
        public Identity clearer(String subject) {
            if (!"pastor".equals(subject)) {
                throw forbidden();
            }
            return identity(subject);
        }

        @Override
        public List<UUID> clearers() {
            return List.of(ids.get("pastor"));
        }

        private static DomainException forbidden() {
            return new DomainException("FORBIDDEN", ErrorKind.FORBIDDEN, "No") {
            };
        }
    }

    private static final class Services implements OpportunityRepository {
        private final Map<UUID, Opportunity> all = new LinkedHashMap<>();
        private final List<VolunteerEvent> events = new ArrayList<>();
        private boolean busy;

        List<VolunteerEvent.Kind> kinds() {
            return events.stream().map(VolunteerEvent::kind).toList();
        }

        @Override
        public Optional<Opportunity> findForChange(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Opportunity> findAll(Collection<UUID> wanted) {
            return all.values().stream().filter(each -> wanted.contains(each.id())).toList();
        }

        @Override
        public List<Opportunity> findOpen() {
            return all.values().stream().filter(Opportunity::isOpen).toList();
        }

        @Override
        public List<Opportunity> findByMinistries(Collection<UUID> ministryIds) {
            return all.values().stream().filter(each -> ministryIds.contains(each.ministryId())).toList();
        }

        @Override
        public void add(Opportunity opportunity) {
            all.put(opportunity.id(), opportunity);
        }

        @Override
        public boolean update(Opportunity opportunity) {
            if (!busy) {
                all.put(opportunity.id(), opportunity);
            }
            return !busy;
        }

        @Override
        public int delete(Collection<UUID> gone) {
            all.keySet().removeAll(gone);
            return gone.size();
        }

        @Override
        public int deleteEndedBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> !each.isOpen() && each.changedAt().isBefore(when));
            return before - all.size();
        }

        @Override
        public void log(VolunteerEvent event) {
            events.add(event);
        }
    }

    private static final class Offers implements CandidacyRepository {
        private final Map<List<UUID>, Candidacy> all = new LinkedHashMap<>();

        @Override
        public Optional<Candidacy> find(UUID opportunityId, UUID accountId) {
            return Optional.ofNullable(all.get(List.of(opportunityId, accountId)));
        }

        @Override
        public List<Candidacy> findIn(Collection<UUID> opportunityIds) {
            return all.values().stream().filter(each -> opportunityIds.contains(each.opportunityId()))
                    .filter(each -> each.status() != Candidacy.Status.DECLINED).toList();
        }

        @Override
        public List<Candidacy> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public void save(Candidacy candidacy) {
            all.put(List.of(candidacy.opportunityId(), candidacy.accountId()), candidacy);
        }

        @Override
        public void delete(UUID opportunityId, UUID accountId) {
            all.remove(List.of(opportunityId, accountId));
        }

        @Override
        public void deleteAll(UUID accountId) {
            all.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteDeclinedBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> each.status() == Candidacy.Status.DECLINED
                    && each.changedAt().isBefore(when));
            return before - all.size();
        }
    }

    private static final class Clearances implements ClearanceRepository {
        private final Map<List<Object>, Clearance> all = new LinkedHashMap<>();

        @Override
        public Optional<Clearance> findUntilCommit(UUID accountId, Risk risk) {
            return Optional.ofNullable(all.get(List.of(accountId, risk)));
        }

        @Override
        public List<Clearance> findAll() {
            return List.copyOf(all.values());
        }

        @Override
        public List<Clearance> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public void save(Clearance clearance) {
            all.put(List.of(clearance.accountId(), clearance.risk()), clearance);
        }

        @Override
        public boolean delete(UUID accountId, Risk risk) {
            return all.remove(List.of(accountId, risk)) != null;
        }

        @Override
        public void deleteAll(UUID accountId) {
            all.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteExpiredBefore(LocalDate day) {
            final int before = all.size();
            all.values().removeIf(each -> each.until().isBefore(day));
            return before - all.size();
        }
    }
}
