package com.koinonia.planner.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.Pastors.Pastor;
import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.groups.HomePlanning;
import com.koinonia.groups.Rhythm;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.planner.model.HomeCall;
import com.koinonia.planner.model.PlannerException;
import com.koinonia.planner.model.PlannerSettings;
import com.koinonia.planner.model.Streets;
import com.koinonia.planner.model.gateways.HomeCallRepository;
import com.koinonia.planner.model.gateways.PlannerSettingsRepository;
import com.koinonia.planner.usecase.PlanGroupsUseCase.Goal;
import com.koinonia.planner.usecase.PlanGroupsUseCase.Result;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.territory.CityPlaces;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class PlannerUseCasesTest {
    private static final String PASTOR = "pastor";
    private static final String BOSS = "superadmin";
    private static final double METER = 1 / 111_195.0;
    private static final HomePlanning.Slot SLOT = new HomePlanning.Slot(DayOfWeek.FRIDAY, LocalTime.of(19, 0),
            Rhythm.EVERY_WEEK);

    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };

    private final Planning planning = new Planning();
    private final City city = new City();
    private final Map<UUID, UUID> households = new HashMap<>();
    private final Settings settings = new Settings();
    private final Calls calls = new Calls();
    private final SentNotices notices = new SentNotices();
    private final Pastors pastors = Mockito.mock(Pastors.class);
    private final Supervision supervision = Mockito.mock(Supervision.class);
    private final People people = Mockito.mock(People.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), ZoneOffset.UTC);
    private final FindSeekersUseCase near = new FindSeekersUseCase(planning, city, settings, Streets.STRAIGHT);
    private final PlanGroupsUseCase plan = new PlanGroupsUseCase(pastors, planning, city, accounts -> households,
            settings, near, Streets.STRAIGHT);
    private final CallForHomesUseCase call = new CallForHomesUseCase(pastors, planning, city, calls,
            () -> List.copyOf(city.at.keySet()), notices, DIRECT, clock);
    private final AdjustPlannerUseCase adjust = new AdjustPlannerUseCase(supervision, people, settings, clock);

    PlannerUseCasesTest() {
        Mockito.when(pastors.pastor(PASTOR)).thenReturn(new Pastor(UUID.randomUUID(), true));
        Mockito.when(pastors.pastor(BOSS)).thenReturn(new Pastor(UUID.randomUUID(), false));
        Mockito.when(people.caller(BOSS)).thenReturn(new Identity(UUID.randomUUID(), "Kandres", "0000AAAA"));
    }

    @Test
    void oneGroupBeginsWhereItHelpsMostAndSaysWhy() {
        waiting(7, 0, false, false);
        home("Lejos", 2500, 12, true, 0);
        home("Cerca", 100, 12, false, 1);
        home("Chica", 0, 4, true, 0);
        home("Media", 900, 9, true, 0);
        home("Más lejos", 2900, 9, true, 0);
        final Result result = plan.plan(PASTOR, Goal.NEW_GROUP, SLOT);
        assertThat(result.decides()).isTrue();
        assertThat(result.options()).hasSize(3).allSatisfy(each -> assertThat(each.homes()).hasSize(1));
        final PlanGroupsUseCase.Chosen best = result.options().getFirst().homes().getFirst();
        // For seven people, 800 meters less are worth more than the rest of a home.
        assertThat(best.host()).isEqualTo("Cerca");
        final PlanGroupsUseCase.Chosen second = result.options().get(1).homes().getFirst();
        assertThat(second.host()).isEqualTo("Media");
        assertThat(best.people()).isEqualTo(7);
        assertThat(best.area()).isEqualTo("Barrio");
        assertThat(best.average() % 100).isZero();
        assertThat(best.why()).anyMatch(each -> each.startsWith("Pueden llegar 7 personas"))
                .anyMatch(each -> each.contains("descanse"))
                .contains("Todos podrían llegar a pie en 20 minutos o menos.");
        assertThat(second.why()).contains("No recibe otro grupo.", "Se entra sin escaleras o hay ascensor.");
        // Whoever reads it learns nothing about a person.
        assertThat(result.toString()).doesNotContain(planning.waiting.keySet().iterator().next().toString());
    }

    @Test
    void whoLivesFarMayNeedARideAndSmallNumbersStayHidden() {
        waiting(6, 2000, false, false);
        home("Casa", 0, 14, true, 0);
        assertThat(plan.plan(PASTOR, Goal.NEW_GROUP, SLOT).options().getFirst().homes().getFirst().why())
                .contains("6 personas quedan a más de 20 minutos a pie: pregunta si necesitan transporte.");
        waiting(2, 0, false, false);
        assertThat(plan.plan(PASTOR, Goal.NEW_GROUP, SLOT).options().getFirst().homes().getFirst().why())
                .contains("Hay personas que quedan a más de 20 minutos a pie: pregunta si necesitan transporte.");
    }

    @Test
    void whenBothPartsAreManyTheNumberIsTold() {
        waiting(5, 2000, false, false);
        waiting(6, 0, false, false);
        home("Casa", 0, 14, true, 0);
        assertThat(plan.plan(PASTOR, Goal.NEW_GROUP, SLOT).options().getFirst().homes().getFirst().why())
                .contains("5 personas quedan a más de 20 minutos a pie: pregunta si necesitan transporte.");
    }

    @Test
    void whatTheHostSaidIsToldBeforeAskingThem() {
        waiting(6, 0, false, false);
        final UUID host = UUID.randomUUID();
        city.put(host, 0);
        planning.fit.add(new HomePlanning.Home(UUID.randomUUID(), host, "Ana", 12, false, false, false, true, 2));
        assertThat(plan.plan(PASTOR, Goal.NEW_GROUP, SLOT).options().getFirst().homes().getFirst().why())
                .contains("Ya recibe 2 grupos: piensa si conviene que descanse.",
                        "No recibe niños y no hay parqueadero.",
                        "Antes de proponerle algo, habla con esa persona: así lo pidió.")
                .noneMatch(each -> each.contains("sin escaleras"));
    }

    @Test
    void withoutADayAnHourOrARhythmNothingIsPlanned() {
        final UUID offer = home("Casa", 0, 10, true, 0);
        for (final HomePlanning.Slot slot : List.of(
                new HomePlanning.Slot(null, SLOT.time(), SLOT.rhythm()),
                new HomePlanning.Slot(SLOT.day(), null, SLOT.rhythm()),
                new HomePlanning.Slot(SLOT.day(), SLOT.time(), null))) {
            assertThatThrownBy(() -> plan.plan(PASTOR, Goal.NEW_GROUP, slot)).hasMessageContaining("Elige");
            assertThatThrownBy(() -> plan.prepare(PASTOR, offer, slot, "Grupo", "AAAA"))
                    .isInstanceOf(PlannerException.class);
        }
        assertThat(planning.prepared).isEmpty();
    }

    @Test
    void peopleFindAPlaceInNewHomesAndInGroupsThatGoOn() {
        waiting(9, 0, false, false);
        waiting(8, 6000, false, false);
        planning.waiting.put(UUID.randomUUID(), new HomePlanning.Needs(false, false));
        home("Norte", 6000, 12, true, 0);
        final UUID host = UUID.randomUUID();
        city.put(host, 0);
        planning.going.add(new HomePlanning.Going(UUID.randomUUID(), "Grupo del sur", host, 3, false));
        home("Sur", 200, 10, true, 0);
        final Result result = plan.plan(PASTOR, Goal.SPREAD, SLOT);
        assertThat(result.unplaced().number()).isNull();
        assertThat(result.options()).isNotEmpty();
        final PlanGroupsUseCase.Option first = result.options().getFirst();
        assertThat(first.homes()).extracting(PlanGroupsUseCase.Chosen::host).containsExactlyInAnyOrder("Norte", "Sur");
        assertThat(first.pending().number()).isZero();
        assertThat(result.zones()).isEmpty();
        // Few people are never counted out loud.
        assertThat(first.groups()).allSatisfy(each -> assertThat(each.people().number()).isNull());
    }

    @Test
    void whereNobodyOffersAHomeIsToldAsANeighbourhood() {
        waiting(11, 0, false, false);
        waiting(1, 9000, false, false);
        home("Lejísimos", 14_000, 12, true, 0);
        final UUID other = UUID.randomUUID();
        city.put(other, 500);
        planning.others.add(other);
        final Result result = plan.plan(BOSS, Goal.GAPS, SLOT);
        assertThat(result.decides()).isFalse();
        assertThat(result.options()).isEmpty();
        assertThat(result.zones()).containsExactly(new PlanGroupsUseCase.Zone("Barrio", 11, 2, 1));
        assertThat(result.scattered().number()).isNull();
        assertThat(result.offered()).isEqualTo(2);
        assertThat(result.fit()).isOne();
        assertThat(result.others()).containsExactly(new HomePlanning.Fit(DayOfWeek.TUESDAY, Rhythm.ONCE_A_MONTH, 4));
    }

    @Test
    void thoseWhoLiveTogetherAreNotSeparated() {
        waiting(6, 0, false, false);
        final UUID house = UUID.randomUUID();
        planning.waiting.keySet().stream().limit(2).forEach(each -> households.put(each, house));
        home("Casa", 0, 5, true, 0);
        assertThat(plan.plan(PASTOR, Goal.NEW_GROUP, SLOT).options().getFirst().homes().getFirst().people())
                .isEqualTo(5);
    }

    @Test
    void onlyAPastorDecides() {
        final UUID offer = home("Casa", 0, 10, true, 0);
        assertThatThrownBy(() -> plan.prepare(BOSS, offer, SLOT, "Grupo", "AAAA")).isInstanceOf(
                PlannerException.class);
        plan.prepare(PASTOR, offer, SLOT, "Grupo", "AAAA");
        assertThat(planning.prepared).containsExactly("Grupo AAAA 12");
        assertThatThrownBy(() -> plan.prepare(PASTOR, offer, new HomePlanning.Slot(null, null, null), "Grupo", "A"))
                .isInstanceOf(PlannerException.class);
        assertThatThrownBy(() -> plan.plan(PASTOR, null, SLOT)).hasMessageContaining("Elige");
        assertThatThrownBy(() -> plan.tell(BOSS, UUID.randomUUID())).isInstanceOf(PlannerException.class);
        assertThatThrownBy(() -> plan.tell(PASTOR, UUID.randomUUID())).isInstanceOf(PlannerException.class);
    }

    @Test
    void onlyThoseWhoWouldReachAGroupHearAboutIt() {
        waiting(6, 0, false, false);
        waiting(2, 1800, true, false);
        waiting(1, 0, false, true);
        waiting(3, 8000, false, false);
        final UUID host = UUID.randomUUID();
        city.put(host, 0);
        final UUID group = UUID.randomUUID();
        planning.going.add(new HomePlanning.Going(group, "Grupo", host, 5, false));
        assertThat(near.of(host, false)).hasSize(6);
        assertThat(near.of(host, true)).hasSize(7);
        assertThat(near.of(UUID.randomUUID(), true)).isEmpty();
        assertThat(plan.tell(PASTOR, group).number()).isEqualTo(6);
    }

    @Test
    void theChurchAsksEveryoneAndNobodyInParticular() {
        waiting(2, 0, false, false);
        call.call(PASTOR, "Barrio");
        call.call(PASTOR, "Barrio");
        // Once, although it was published again.
        assertThat(notices.all()).hasSize(2).allMatch(each -> each.kind() == NoticeKind.HOME_CALL);
        assertThat(call.read("ana")).containsExactly("Barrio");
        planning.offers = true;
        assertThat(call.read("ana")).isEmpty();
        assertThat(call.open(BOSS)).hasSize(1);
        assertThatThrownBy(() -> call.call(BOSS, "Barrio")).isInstanceOf(PlannerException.class);
        assertThatThrownBy(() -> call.call(PASTOR, "Otro")).hasMessageContaining("barrio");
        call.close(PASTOR, calls.all.getFirst().id());
        assertThat(call.open(PASTOR)).isEmpty();
        assertThat(call.forgetOld()).isZero();
    }

    @Test
    void whoRunsThePlatformAdjustsIt() {
        final PlannerSettings before = adjust.read(BOSS);
        adjust.adjust(BOSS, new PlannerSettings(4000, 800, 6, 9, 14, 2, before.version()));
        assertThat(settings.now.reach()).isEqualTo(4000);
        settings.busy = true;
        assertThatThrownBy(() -> adjust.adjust(BOSS, settings.now)).isInstanceOf(PlannerException.class);
        Mockito.verify(supervision, Mockito.times(3)).check(BOSS);
    }

    private void waiting(int howMany, int north, boolean closeBy, boolean stepFree) {
        for (int each = 0; each < howMany; each++) {
            final UUID id = UUID.randomUUID();
            city.put(id, north + each * 20);
            planning.waiting.put(id, new HomePlanning.Needs(closeBy, stepFree));
        }
    }

    private UUID home(String host, int north, int room, boolean stepFree, int groups) {
        final UUID account = UUID.randomUUID();
        city.put(account, north);
        final UUID offer = UUID.randomUUID();
        planning.fit.add(new HomePlanning.Home(offer, account, host, room, stepFree, true, true, false, groups));
        return offer;
    }

    private static final class Planning implements HomePlanning {
        private final Map<UUID, Needs> waiting = new HashMap<>();
        private final List<Home> fit = new ArrayList<>();
        private final List<UUID> others = new ArrayList<>();
        private final List<Going> going = new ArrayList<>();
        private final List<String> prepared = new ArrayList<>();
        private boolean offers;

        @Override
        public Homes homes(Slot slot) {
            return new Homes(fit.size() + others.size(), fit, others);
        }

        @Override
        public Map<UUID, Needs> seekers() {
            return waiting;
        }

        @Override
        public List<Going> going() {
            return going;
        }

        @Override
        public void prepare(UUID offerId, Slot slot, String name, String leaderCode, int most) {
            prepared.add(name + " " + leaderCode + " " + most);
        }

        @Override
        public int tell(Collection<UUID> seekers, UUID groupId) {
            return seekers.size();
        }

        @Override
        public List<Fit> alternatives(LocalTime time) {
            return List.of(new Fit(DayOfWeek.TUESDAY, Rhythm.ONCE_A_MONTH, 4),
                    new Fit(DayOfWeek.TUESDAY, Rhythm.LAST_WEEK, 3), new Fit(DayOfWeek.MONDAY, Rhythm.EVERY_WEEK, 1));
        }

        @Override
        public List<UUID> mayBeInvited(Collection<UUID> accounts) {
            return List.copyOf(accounts);
        }

        @Override
        public boolean offers(String subject) {
            return offers;
        }
    }

    private static final class City implements CityPlaces {
        private final Map<UUID, HomePlaces.Point> at = new HashMap<>();

        private void put(UUID account, int north) {
            at.put(account, new HomePlaces.Point(3.4 + north * METER, -76.5));
        }

        @Override
        public Map<UUID, HomePlaces.Point> of(Collection<UUID> accounts) {
            return at.entrySet().stream().filter(each -> accounts.contains(each.getKey()))
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }

        @Override
        public Optional<String> nameAt(double latitude, double longitude) {
            return Optional.of("Barrio");
        }

        @Override
        public Optional<String> named(String written) {
            return Optional.of(written).filter("Barrio"::equals);
        }
    }

    private static final class Settings implements PlannerSettingsRepository {
        private PlannerSettings now = new PlannerSettings(3000, 1000, 5, 8, 12, 1, 1);
        private boolean busy;

        @Override
        public PlannerSettings find() {
            return now;
        }

        @Override
        public boolean update(PlannerSettings settings, UUID by, Instant when) {
            now = busy ? now : settings;
            return !busy;
        }
    }

    private static final class Calls implements HomeCallRepository {
        private final List<HomeCall> all = new ArrayList<>();

        @Override
        public List<HomeCall> findOpen(LocalDate today) {
            return List.copyOf(all);
        }

        @Override
        public void save(HomeCall call) {
            all.removeIf(each -> each.area().equals(call.area()));
            all.add(call);
        }

        @Override
        public void delete(UUID id) {
            all.removeIf(each -> each.id().equals(id));
        }

        @Override
        public int deleteBefore(LocalDate day) {
            return 0;
        }
    }
}
