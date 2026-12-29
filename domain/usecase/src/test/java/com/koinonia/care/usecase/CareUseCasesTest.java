package com.koinonia.care.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Carers;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Quotas;
import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareEvent.Kind;
import com.koinonia.care.model.CareException;
import com.koinonia.care.model.CareStatus;
import com.koinonia.care.model.Help;
import com.koinonia.care.model.Incident;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import com.koinonia.care.model.gateways.IncidentRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.notices.SentNotices.Sent;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.HomeCompanions;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CareUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final LocalTime TEN = LocalTime.of(10, 0);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final UUID RECORD = UUID.randomUUID();
    private static final String WRONG = "Pidió dinero y no se quiso ir";

    private final Map<String, UUID> accounts = new LinkedHashMap<>();
    private final Set<UUID> team = new LinkedHashSet<>();
    private final Set<UUID> cleared = new LinkedHashSet<>();
    private final Set<UUID> apart = new LinkedHashSet<>();
    private final Set<Purpose> granted = EnumSet.allOf(Purpose.class);
    private final SentNotices notices = new SentNotices();
    private final Cases cases = new Cases();
    private final Incidents incidents = new Incidents();
    private String address = "Calle inventada 1";
    private boolean adult = true;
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
    private AskForCareUseCase ask;
    private CoordinateCareUseCase coordinate;
    private GoToCareUseCase go;
    private AttendIncidentsUseCase attend;

    @BeforeEach
    void aTeamAndSomeoneWhoNeedsHelp() {
        for (final String name : List.of("rosa", "pastor", "gloria", "leo", "luz", "ajeno", "secretaria")) {
            accounts.put(name, UUID.randomUUID());
        }
        team.addAll(List.of(id("pastor"), id("gloria")));
        cleared.addAll(List.of(id("leo"), id("luz"), id("gloria")));
        final People people = fake(People.class, (method, given) -> switch (method) {
            case "caller" -> identity(id((String) given[0]));
            case "recordKeeper" -> {
                allow(Set.of("secretaria", "pastor").contains(given[0]));
                yield identity(id((String) given[0]));
            }
            case "isInCommunity" -> true;
            default -> ((Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList();
        });
        final Carers carers = fake(Carers.class, (method, given) -> {
            if (method.equals("team")) {
                return team.stream().map(this::identity).toList();
            }
            allow(team.contains(id((String) given[0])));
            return identity(id((String) given[0]));
        });
        final HomeCompanions companions = fake(HomeCompanions.class, (method, given) ->
                method.equals("cleared") ? List.copyOf(cleared) : cleared.contains(given[0]));
        final Safeguards safeguards = fake(Safeguards.class,
                (method, given) -> apart.contains(given[0]) || apart.contains(given[1]));
        final HomeAddresses addresses = fake(HomeAddresses.class, (method, given) -> Optional.of(
                new Resident((UUID) given[0], (UUID) given[1], given[0] == null ? "Don Julio" : "Rosa", address,
                        "+573001234567", adult)));
        final KeepCareUseCase keep = new KeepCareUseCase(people, carers, companions, safeguards, addresses, cases,
                incidents, notices, clock);
        ask = new AskForCareUseCase(people, fake(Quotas.class, (method, given) -> null),
                fake(Consents.class, (method, given) -> granted), addresses, cases, keep, DIRECT);
        coordinate = new CoordinateCareUseCase(people, carers, companions, addresses, cases, incidents, keep, DIRECT);
        go = new GoToCareUseCase(people, cases, keep, DIRECT);
        attend = new AttendIncidentsUseCase(fake(Protection.class, (method, given) -> identity(id((String) given[0]))),
                carers, addresses, cases, incidents, keep, DIRECT);
    }

    @Test
    void goesFromAskingToTheNextVisit() {
        assertThat(ask.own("rosa")).isEmpty();
        ask.ask("rosa", Set.of(Help.COMPANY));
        assertThat(notices.all()).containsExactlyInAnyOrder(new Sent(NoticeKind.CARE_WAITING, id("pastor")),
                new Sent(NoticeKind.CARE_WAITING, id("gloria")));
        assertThat(ask.own("rosa").orElseThrow().responsible()).isNull();
        rejected("NOT_FOUND", () -> propose("pastor", "leo", "luz"));
        coordinate.give("gloria", only().id(), id("pastor"), 1);
        assertThat(ask.own("rosa").orElseThrow().responsible()).isEqualTo("pastor");
        assertThat(coordinate.phone("pastor", only().id())).isEqualTo("+573001234567");
        rejected("NOT_FOUND", () -> coordinate.phone("gloria", only().id()));

        rejected("TWO_PEOPLE", () -> propose("pastor", "leo"));
        rejected("NOT_FOUND", () -> propose("gloria", "leo", "luz"));
        propose("pastor", "leo", "luz");
        rejected("VISIT_OPEN", () -> propose("pastor", "leo", "luz"));
        // Until the person says yes nobody goes nor sees anything.
        assertThat(go.assigned("leo")).isEmpty();
        rejected("NOT_FOUND", () -> go.address("leo", visit().id()));
        rejected("PERSON_ANSWERS", () -> coordinate.acceptFor("pastor", only().id(), visit().id()));
        rejected("NOT_FOUND", () -> ask.answer("ajeno", visit().id(), true));
        assertThat(ask.own("rosa").orElseThrow().visit().companions()).hasSize(2);
        ask.answer("rosa", visit().id(), true);

        assertThat(go.assigned("leo")).singleElement().satisfies(mine -> {
            assertThat(mine.name()).isEqualTo("Rosa");
            assertThat(mine.showsAddress()).isTrue();
        });
        assertThat(go.address("leo", visit().id()).address()).isEqualTo(address);
        rejected("NOT_FOUND", () -> go.address("ajeno", visit().id()));
        go.finish("luz", visit().id());
        rejected("NOT_FOUND", () -> go.address("leo", visit().id()));

        rejected("TALK_FIRST", () -> propose("pastor", "leo"));
        coordinate.talked("pastor", only().id(), only().version());
        rejected("CARE_CHANGED", () -> coordinate.talked("pastor", only().id(), only().version()));
        // They already know them.
        propose("pastor", "leo");
        ask.answer("rosa", visit().id(), false);
        assertThat(visit().status()).isEqualTo(OutingStatus.DECLINED);
        final CoordinateCareUseCase.Desk desk = coordinate.desk("pastor");
        assertThat(desk.companions()).extracting(CoordinateCareUseCase.Person::name).contains("leo", "luz");
        assertThat(desk.cases()).singleElement().satisfies(each -> {
            assertThat(each.visits()).isEqualTo(1);
            assertThat(each.mine()).isTrue();
        });
        assertThat(cases.log).extracting(CareEvent::kind).containsExactly(Kind.ASKED, Kind.ASSIGNED, Kind.PHONE_READ,
                Kind.PROPOSED, Kind.ACCEPTED, Kind.ADDRESS_READ, Kind.DONE, Kind.TALKED, Kind.PROPOSED, Kind.DECLINED);
    }

    @Test
    void onlyAdultsWithAnAddressWhoAllowIt() {
        rejected("INVALID_CARE", () -> ask.ask("rosa", Set.of()));
        adult = false;
        rejected("UNDERAGE", () -> ask.ask("rosa", Set.of(Help.HOUSE)));
        adult = true;
        address = null;
        rejected("ADDRESS_NEEDED", () -> ask.ask("rosa", Set.of(Help.HOUSE)));
        granted.clear();
        rejected("CONSENT_NEEDED", () -> ask.ask("rosa", Set.of(Help.HOUSE)));
    }

    @Test
    void whoDoesNotUseTheApplicationAnswersByPhone() {
        rejected("PERMISSION_NEEDED", () -> coordinate.register("secretaria", RECORD, Set.of(Help.ERRANDS), false));
        rejected("INVALID_CARE", () -> coordinate.register("gloria", RECORD, Set.of(Help.ERRANDS), true));
        coordinate.register("secretaria", RECORD, Set.of(Help.ERRANDS), true);
        rejected("ALREADY_OPEN", () -> coordinate.register("secretaria", RECORD, Set.of(Help.ERRANDS), true));
        rejected("INVALID_CARE", () -> coordinate.desk("secretaria"));
        coordinate.give("gloria", only().id(), null, 1);
        propose("gloria", "gloria", "leo");
        // Who goes cannot say that the person accepted.
        rejected("SOMEONE_ELSE_ASKS", () -> coordinate.acceptFor("gloria", only().id(), visit().id()));
        coordinate.cancelVisit("gloria", only().id(), visit().id());
        propose("gloria", "luz", "leo");
        coordinate.acceptFor("gloria", only().id(), visit().id());
        assertThat(go.address("leo", visit().id()).name()).isEqualTo("Don Julio");
        assertThat(notices.all()).extracting(Sent::kind).doesNotContain(NoticeKind.CARE_CHANGED);
        coordinate.close("pastor", only().id(), only().version());
        assertThat(visit().status()).isEqualTo(OutingStatus.CANCELLED);
        assertThat(go.assigned("leo")).isEmpty();
    }

    @Test
    void onlyWhoAPastorClearedGoes() {
        accepted();
        rejected("NOT_FOUND", () -> go.finish("ajeno", visit().id()));
        // Without one of them a first visit would be of one person alone.
        cleared.remove(id("luz"));
        rejected("NOT_FOUND", () -> go.address("leo", visit().id()));
        assertThat(go.assigned("luz")).isEmpty();
        go.cannotGo("leo", visit().id());
        assertThat(notices.all()).contains(new Sent(NoticeKind.CARE_VISIT, id("luz")),
                new Sent(NoticeKind.CARE_CHANGED, id("rosa")));
        rejected("CANNOT_GO", () -> propose("pastor", "leo", "luz"));
        rejected("CANNOT_GO", () -> propose("pastor", "leo", "ajeno"));
        cleared.add(id("luz"));
        propose("pastor", "leo", "luz");
        cleared.remove(id("leo"));
        rejected("CARE_CHANGED", () -> ask.answer("rosa", visit().id(), true));
        apart.add(id("luz"));
        cleared.add(id("leo"));
        rejected("CARE_CHANGED", () -> ask.answer("rosa", visit().id(), true));
    }

    @Test
    void whoIsBlockedOrIsThePersonNeitherSeesNorLeads() {
        team.add(id("rosa"));
        ask.ask("rosa", Set.of(Help.PRAYER));
        assertThat(coordinate.desk("rosa").cases()).isEmpty();
        assertThat(notices.all()).extracting(Sent::accountId).doesNotContain(id("rosa"));
        rejected("CANNOT_LEAD", () -> coordinate.give("pastor", only().id(), id("rosa"), 1));
        rejected("CANNOT_LEAD", () -> coordinate.give("pastor", only().id(), id("leo"), 1));
        apart.add(id("gloria"));
        assertThat(coordinate.desk("gloria").cases()).isEmpty();
        rejected("NOT_FOUND", () -> coordinate.give("gloria", only().id(), null, 1));
    }

    @Test
    void whomAReportIsAboutStopsAndNeverReadsIt() {
        accepted();
        rejected("NOT_FOUND", () -> attend.report("ajeno", only().id(), null, WRONG));
        rejected("INVALID_CARE", () -> attend.report("rosa", only().id(), id("ajeno"), WRONG));
        rejected("INVALID_CARE", () -> attend.report("rosa", only().id(), id("rosa"), WRONG));
        rejected("INVALID_CARE", () -> attend.report("rosa", only().id(), id("leo"), "corto"));
        attend.report("rosa", only().id(), id("leo"), WRONG);
        assertThat(visit().status()).isEqualTo(OutingStatus.CANCELLED);
        rejected("CANNOT_GO", () -> propose("pastor", "leo", "luz"));
        assertThat(notices.all()).contains(new Sent(NoticeKind.CARE_INCIDENT, id("pastor")));

        attend.report("rosa", only().id(), id("pastor"), WRONG);
        assertThat(only().status()).isEqualTo(CareStatus.WAITING);
        assertThat(coordinate.desk("pastor").cases()).isEmpty();
        assertThat(attend.list("pastor")).extracting(AttendIncidentsUseCase.Reported::about).containsExactly("leo");
        assertThat(attend.list("gloria")).hasSize(2);
        final UUID aboutPastor = incidents.kept.values().stream().filter(each -> id("pastor").equals(each.aboutId()))
                .findFirst().orElseThrow().id();
        rejected("NOT_FOUND", () -> attend.review("pastor", aboutPastor, "Hablamos con la familia"));
        attend.review("gloria", aboutPastor, "Hablamos con la familia");
        rejected("CARE_CHANGED", () -> attend.review("gloria", aboutPastor, "Hablamos con la familia"));
        assertThat(coordinate.desk("pastor").cases()).hasSize(1);
        // Even when the person leaves.
        ask.erase(id("rosa"));
        assertThat(cases.kept).isEmpty();
        assertThat(attend.list("gloria")).hasSize(2).last().satisfies(each ->
                assertThat(each.incident().isReviewed() ? each.reviewer() : "gloria").isEqualTo("gloria"));
    }

    @Test
    void thePersonStopsItWhenTheyWant() {
        accepted();
        ask.ask("rosa", Set.of(Help.HOUSE, Help.PRAYER));
        assertThat(only().help()).containsExactlyInAnyOrder(Help.HOUSE, Help.PRAYER);
        ask.withdraw("rosa");
        assertThat(only().status()).isEqualTo(CareStatus.CLOSED);
        assertThat(ask.own("rosa")).isEmpty();
        rejected("NOT_FOUND", () -> go.address("leo", visit().id()));
        rejected("NOT_FOUND", () -> ask.withdraw("rosa"));
        assertThat(notices.all()).contains(new Sent(NoticeKind.CARE_VISIT, id("leo")),
                new Sent(NoticeKind.CARE_WAITING, id("pastor")));
        now = now.plus(Duration.ofDays(91));
        assertThat(coordinate.review()).isEqualTo(1);
        assertThat(cases.kept).isEmpty();
        ask.ask("rosa", Set.of(Help.COMPANY));
        ask.erase(id("rosa"));
        assertThat(cases.kept).isEmpty();
    }

    @Test
    void thePersonMayChangeTheirMindAboutOneVisit() {
        accepted();
        ask.answer("rosa", visit().id(), false);
        rejected("NOT_FOUND", () -> go.address("leo", visit().id()));
        assertThat(notices.all().stream().filter(new Sent(NoticeKind.CARE_VISIT, id("leo"))::equals)).hasSize(2);
        assertThat(only().status()).isEqualTo(CareStatus.ACTIVE);
    }

    @Test
    void nobodyIsForgotten() {
        accepted();
        attend.report("leo", only().id(), null, WRONG);
        assertThat(coordinate.review()).isZero();
        now = now.plus(Duration.ofDays(2));
        assertThat(coordinate.review()).isEqualTo(1);
        assertThat(visit().status()).isEqualTo(OutingStatus.ACCEPTED);
        // The address does not wait for whoever forgot to finish.
        rejected("NOT_FOUND", () -> go.address("leo", visit().id()));
        now = now.plus(Duration.ofDays(6));
        assertThat(coordinate.review()).isEqualTo(1);
        assertThat(visit().status()).isEqualTo(OutingStatus.CANCELLED);
        team.remove(id("pastor"));
        assertThat(coordinate.review()).isEqualTo(1);
        assertThat(only().status()).isEqualTo(CareStatus.WAITING);
        assertThat(coordinate.review()).isEqualTo(1);
        now = now.plus(Duration.ofDays(731));
        coordinate.review();
        assertThat(incidents.kept).isEmpty();
    }

    private void accepted() {
        ask.ask("rosa", Set.of(Help.COMPANY));
        coordinate.give("pastor", only().id(), null, 1);
        propose("pastor", "leo", "luz");
        ask.answer("rosa", visit().id(), true);
    }

    private void propose(String who, String... companions) {
        coordinate.propose(who, only().id(), TODAY, TEN, List.of(companions).stream().map(this::id).toList(),
                only().version());
    }

    private CareCase only() {
        return cases.kept.values().iterator().next();
    }

    private Outing visit() {
        return cases.findVisits(only().id()).getFirst();
    }

    private UUID id(String name) {
        return accounts.get(name);
    }

    private Identity identity(UUID id) {
        return accounts.entrySet().stream().filter(each -> each.getValue().equals(id))
                .map(each -> new Identity(id, each.getKey(), "CODE")).findFirst().orElseThrow();
    }

    private static void allow(boolean allowed) {
        if (!allowed) {
            throw CareException.invalid("FORBIDDEN");
        }
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, given) -> answer.to(method.getName(), given)));
    }

    private interface Answer {
        Object to(String method, Object[] given);
    }

    private static final class Cases implements CareRepository {
        private final Map<UUID, CareCase> kept = new LinkedHashMap<>();
        private final List<Outing> visits = new ArrayList<>();
        private final List<CareEvent> log = new ArrayList<>();

        @Override
        public Optional<CareCase> find(UUID id) {
            return Optional.ofNullable(kept.get(id));
        }

        @Override
        public Optional<CareCase> findForChange(UUID id) {
            return find(id);
        }

        @Override
        public Optional<CareCase> findOpenOf(UUID accountId) {
            return findAllOf(accountId).stream().filter(CareCase::isOpen).findFirst();
        }

        @Override
        public List<CareCase> findAllOf(UUID accountId) {
            return kept.values().stream().filter(each -> accountId.equals(each.accountId())).toList();
        }

        @Override
        public List<CareCase> findOpen() {
            return kept.values().stream().filter(CareCase::isOpen).toList();
        }

        @Override
        public boolean add(CareCase care) {
            final boolean repeated = findOpen().stream().anyMatch(each ->
                    care.recordId() != null && care.recordId().equals(each.recordId()));
            return !repeated && kept.put(care.id(), care) == null;
        }

        @Override
        public boolean update(CareCase care) {
            return kept.get(care.id()).version() == care.version() - 1 && kept.replace(care.id(), care) != null;
        }

        @Override
        public void delete(UUID id) {
            kept.remove(id);
        }

        @Override
        public int deleteClosedBefore(Instant when) {
            final int before = kept.size();
            kept.values().removeIf(each -> !each.isOpen() && each.closedAt().isBefore(when));
            return before - kept.size();
        }

        @Override
        public Optional<Outing> findVisit(UUID id) {
            return visits.stream().filter(each -> each.id().equals(id)).findFirst();
        }

        @Override
        public List<Outing> findVisits(UUID caseId) {
            return visits.reversed().stream().filter(each -> each.caseId().equals(caseId)).toList();
        }

        @Override
        public List<Outing> findOpenVisits() {
            return visits.stream().filter(each -> each.status().isOpen()).toList();
        }

        @Override
        public void addVisit(Outing visit) {
            visits.add(visit);
        }

        @Override
        public boolean updateVisit(Outing visit) {
            visits.replaceAll(each -> each.id().equals(visit.id()) ? visit : each);
            return true;
        }

        @Override
        public void log(CareEvent event) {
            log.add(event);
        }
    }

    private static final class Incidents implements IncidentRepository {
        private final Map<UUID, Incident> kept = new LinkedHashMap<>();

        @Override
        public void add(Incident incident) {
            kept.put(incident.id(), incident);
        }

        @Override
        public Optional<Incident> find(UUID id) {
            return Optional.ofNullable(kept.get(id));
        }

        @Override
        public List<Incident> findAll() {
            return kept.values().stream().sorted(Comparator.comparing(Incident::isReviewed)).toList();
        }

        @Override
        public boolean isPendingAbout(UUID accountId) {
            return kept.values().stream().anyMatch(each -> accountId.equals(each.aboutId()) && !each.isReviewed());
        }

        @Override
        public boolean review(Incident incident) {
            return kept.replace(incident.id(), incident) != null;
        }

        @Override
        public int deleteBefore(Instant when) {
            final int before = kept.size();
            kept.values().removeIf(each -> each.createdAt().isBefore(when));
            return before - kept.size();
        }
    }
}
