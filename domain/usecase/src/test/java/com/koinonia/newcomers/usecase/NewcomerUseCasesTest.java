package com.koinonia.newcomers.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Welcomers;
import com.koinonia.newcomers.model.Channel;
import com.koinonia.newcomers.model.Interest;
import com.koinonia.newcomers.model.NewcomerException;
import com.koinonia.newcomers.model.Request;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.model.WelcomeEvent;
import com.koinonia.newcomers.model.WelcomeEvent.Kind;
import com.koinonia.newcomers.model.gateways.WelcomeRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.notices.SentNotices.Sent;
import com.koinonia.people.HomeAddresses;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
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

class NewcomerUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final Request CALL = Request.of(Channel.CALL, "3001234567", Set.of(Interest.KNOW), "Hola");

    private final Map<String, UUID> accounts = new LinkedHashMap<>();
    private final Set<UUID> team = new LinkedHashSet<>();
    private final Set<Purpose> granted = EnumSet.allOf(Purpose.class);
    private final Set<UUID> apart = new LinkedHashSet<>();
    private final SentNotices notices = new SentNotices();
    private final Welcomes welcomes = new Welcomes();
    private Boolean adult;
    private Instant now = Instant.parse("2026-12-29T12:00:00Z");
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
    private AskForCompanyUseCase ask;
    private AccompanyUseCase accompany;

    @BeforeEach
    void aTeamAndSomeoneNew() {
        for (final String name : List.of("ana", "luz", "leo", "pastor")) {
            accounts.put(name, UUID.randomUUID());
        }
        team.addAll(List.of(id("luz"), id("leo"), id("pastor")));
        // Each one answers only what these use cases ask.
        final People people = fake(People.class, (method, given) -> method.equals("caller")
                ? identity(id((String) given[0]))
                : ((java.util.Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList());
        final Welcomers welcomers = fake(Welcomers.class, (method, given) -> {
            if (method.equals("team") || method.equals("companions")) {
                return team.stream().map(this::identity).toList();
            }
            if (!team.contains(id((String) given[0]))) {
                throw NewcomerException.invalid("FORBIDDEN");
            }
            return new Welcomers.Welcomer(identity(id((String) given[0])), given[0].equals("pastor"));
        });
        final Safeguards safeguards = fake(Safeguards.class,
                (method, given) -> apart.contains(given[0]) || apart.contains(given[1]));
        ask = new AskForCompanyUseCase(people, welcomers, fake(Quotas.class, (method, given) -> null),
                fake(Consents.class, (method, given) -> granted), fake(HomeAddresses.class, (method, given) ->
                Optional.ofNullable(adult).map(known -> new HomeAddresses.Resident((UUID) given[0], null, "Ana",
                        null, null, known))), safeguards, welcomes, notices, DIRECT, clock);
        accompany = new AccompanyUseCase(people, welcomers, safeguards, welcomes, notices, DIRECT, clock);
    }

    @Test
    void goesFromAskingToTheEndAndNothingIsKept() {
        assertThat(ask.own("ana")).isEmpty();
        ask.ask("ana", CALL, true);
        assertThat(notices.all()).extracting(Sent::kind).containsOnly(NoticeKind.WELCOME_WAITING).hasSize(3);
        assertThat(ask.own("ana").orElseThrow().companion()).isNull();

        final AccompanyUseCase.Case waiting = accompany.desk("luz").cases().getFirst();
        assertThat(waiting.name()).isEqualTo("ana");
        assertThat(waiting.mine()).isFalse();
        final UUID id = waiting.welcome().id();
        accompany.give("luz", id, null, 1);
        assertThat(ask.own("ana").orElseThrow().companion()).isEqualTo("luz");
        assertThat(accompany.desk("luz").cases().getFirst().mine()).isTrue();
        assertThat(accompany.desk("leo").cases()).isEmpty();
        rejected("NOT_FOUND", () -> accompany.contacted("leo", id, "x", 2));
        accompany.contacted("luz", id, "Nos vemos el domingo", 2);
        assertThat(ask.own("ana").orElseThrow().welcome().nextStep()).isEqualTo("Nos vemos el domingo");
        rejected("WELCOME_CHANGED", () -> accompany.end("luz", id, 2));
        accompany.end("luz", id, 3);
        assertThat(welcomes.kept).isEmpty();
        assertThat(welcomes.log).extracting(WelcomeEvent::kind)
                .containsExactly(Kind.ASKED, Kind.ASSIGNED, Kind.CONTACTED, Kind.ENDED);
        assertThat(notices.all()).contains(new Sent(NoticeKind.WELCOME_CHANGED, id("ana")));
        rejected("NOT_FOUND", () -> accompany.end("luz", id, 3));
    }

    @Test
    void theFiguresFollowEachPersonWithoutNamingThem() {
        final CountNewcomersUseCase count = new CountNewcomersUseCase(welcomes, clock);
        ask.ask("ana", CALL, true);
        assertThat(count.today()).extracting("arrived", "waiting", "silent", "talked").containsExactly(1, 1, 0, 0);
        assertThat(count.today().interests()).hasSize(Interest.values().length);
        assertThat(count.today().interests().values().stream().mapToInt(Integer::intValue).sum())
                .isEqualTo(CALL.interests().size());
        final UUID id = welcomes.findAll().getFirst().id();
        accompany.give("luz", id, null, 1);
        assertThat(count.today()).extracting("waiting", "silent", "talked").containsExactly(0, 1, 0);
        accompany.contacted("luz", id, null, 2);
        assertThat(count.today()).extracting("waiting", "silent", "talked").containsExactly(0, 0, 1);
        accompany.end("luz", id, 3);
        assertThat(count.today()).extracting("arrived", "waiting", "silent", "talked").containsExactly(1, 0, 0, 0);
    }

    @Test
    void thePersonCorrectsOrLeavesWhenTheyWant() {
        ask.ask("ana", CALL, true);
        accompany.give("luz", only(), null, 1);
        ask.ask("ana", Request.of(Channel.IN_PERSON, null, null, null), true);
        assertThat(ask.own("ana").orElseThrow().companion()).isEqualTo("luz");
        assertThat(notices.all()).contains(new Sent(NoticeKind.WELCOME_FOLLOW_UP, id("luz")));
        ask.withdraw("ana");
        assertThat(welcomes.kept).isEmpty();
        assertThat(notices.all()).contains(new Sent(NoticeKind.WELCOME_WITHDRAWN, id("luz")));
        rejected("NOT_FOUND", () -> ask.withdraw("ana"));
        ask.ask("ana", CALL, true);
        ask.erase(id("ana"));
        ask.erase(id("ana"));
        assertThat(welcomes.kept).isEmpty();
    }

    @Test
    void itIsForAdultsWhoAllowIt() {
        rejected("UNDERAGE", () -> ask.ask("ana", CALL, false));
        adult = false;
        rejected("UNDERAGE", () -> ask.ask("ana", CALL, true));
        adult = true;
        granted.clear();
        rejected("CONSENT_NEEDED", () -> ask.ask("ana", CALL, true));
        granted.add(Purpose.PERSONAL_DATA);
        welcomes.busy = true;
        rejected("WELCOME_CHANGED", () -> ask.ask("ana", CALL, true));
    }

    @Test
    void aVisitorWithoutTheApplicationIsWrittenByTheTeam() {
        rejected("INVALID_WELCOME", () -> accompany.register("ana", visitor(Channel.CALL, true)));
        rejected("PERMISSION_NEEDED", () -> accompany.register("luz", visitor(Channel.CALL, false)));
        accompany.register("luz", visitor(Channel.CALL, true));
        rejected("ALREADY_OPEN", () -> accompany.register("leo", visitor(Channel.CALL, true)));
        assertThat(notices.all()).extracting(Sent::accountId).containsExactlyInAnyOrder(id("leo"), id("pastor"));
        assertThat(accompany.desk("leo").cases().getFirst().name()).isEqualTo("Eva");
        accompany.give("leo", only(), null, 1);
        accompany.end("leo", only(), 2);
        assertThat(notices.all()).extracting(Sent::kind).doesNotContain(NoticeKind.WELCOME_CHANGED);
    }

    @Test
    void onlyWhoCoordinatesChoosesSomeoneElse() {
        ask.ask("ana", CALL, true);
        final UUID id = only();
        rejected("CANNOT_ACCOMPANY", () -> accompany.give("luz", id, id("leo"), 1));
        rejected("CANNOT_ACCOMPANY", () -> accompany.give("pastor", id, UUID.randomUUID(), 1));
        accompany.give("pastor", id, id("leo"), 1);
        assertThat(notices.all()).contains(new Sent(NoticeKind.WELCOME_FOLLOW_UP, id("leo")));
        assertThat(accompany.desk("pastor").cases().getFirst().companion()).isEqualTo("leo");
        assertThat(accompany.desk("pastor").team()).hasSize(3);
        assertThat(accompany.desk("leo").team()).isEmpty();
        rejected("NOT_FOUND", () -> accompany.contacted("pastor", id, "x", 2));
        accompany.release("leo", id, 2);
        rejected("WELCOME_CHANGED", () -> accompany.release("leo", id, 3));
        accompany.end("pastor", id, 3);
        assertThat(welcomes.kept).isEmpty();
    }

    @Test
    void whoIsBlockedNeitherSeesNorAccompanies() {
        apart.add(id("leo"));
        ask.ask("ana", CALL, true);
        assertThat(notices.all()).extracting(Sent::accountId).doesNotContain(id("leo"));
        assertThat(accompany.desk("leo").cases()).isEmpty();
        rejected("NOT_FOUND", () -> accompany.give("leo", only(), null, 1));
        rejected("CANNOT_ACCOMPANY", () -> accompany.give("pastor", only(), id("leo"), 1));
        team.add(id("ana"));
        assertThat(accompany.desk("ana").cases()).isEmpty();
    }

    @Test
    void nobodyIsForgotten() {
        ask.ask("ana", CALL, true);
        accompany.register("luz", visitor(Channel.IN_PERSON, true));
        final UUID id = only();
        accompany.give("luz", id, null, 1);
        assertThat(accompany.review()).isZero();
        now = now.plus(Duration.ofDays(3));
        assertThat(accompany.review()).isEqualTo(2);
        assertThat(notices.all()).contains(new Sent(NoticeKind.WELCOME_FOLLOW_UP, id("luz")),
                new Sent(NoticeKind.WELCOME_WAITING, id("leo")));

        team.remove(id("luz"));
        assertThat(accompany.review()).isEqualTo(1);
        assertThat(welcomes.kept.get(id).isWaiting()).isTrue();
        now = now.plus(Duration.ofDays(181));
        assertThat(accompany.review()).isEqualTo(2);
        assertThat(welcomes.kept).isEmpty();
        assertThat(welcomes.log.getLast().kind()).isEqualTo(Kind.EXPIRED);
    }

    private static AccompanyUseCase.Visitor visitor(Channel channel, boolean allowed) {
        return new AccompanyUseCase.Visitor("Eva", channel, "3001234567", Set.of(), allowed);
    }

    private UUID only() {
        return welcomes.kept.keySet().iterator().next();
    }

    private UUID id(String name) {
        return accounts.get(name);
    }

    private Identity identity(UUID id) {
        return accounts.entrySet().stream().filter(each -> each.getValue().equals(id))
                .map(each -> new Identity(id, each.getKey(), "CODE")).findFirst().orElseThrow();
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

    private static final class Welcomes implements WelcomeRepository {
        private final Map<UUID, Welcome> kept = new LinkedHashMap<>();
        private final Map<UUID, Instant> reminded = new HashMap<>();
        private final List<WelcomeEvent> log = new ArrayList<>();
        private boolean busy;

        @Override
        public Optional<Welcome> find(UUID id) {
            return Optional.ofNullable(kept.get(id));
        }

        @Override
        public Optional<Welcome> findOf(UUID accountId) {
            return kept.values().stream().filter(each -> accountId.equals(each.accountId())).findFirst();
        }

        @Override
        public List<Welcome> findAll() {
            return List.copyOf(kept.values());
        }

        @Override
        public boolean add(Welcome welcome) {
            final boolean repeated = welcome.accountId() == null && kept.values().stream().anyMatch(each ->
                    each.accountId() == null && each.request().phone().equals(welcome.request().phone()));
            return !busy && !repeated && kept.put(welcome.id(), welcome) == null;
        }

        @Override
        public boolean update(Welcome welcome) {
            return kept.replace(welcome.id(), welcome) != null;
        }

        @Override
        public boolean delete(UUID id, int version) {
            return kept.containsKey(id) && kept.get(id).version() == version && kept.remove(id) != null;
        }

        @Override
        public List<Welcome> claimForgotten(Instant now, Instant quiet, Instant followed) {
            final List<Welcome> found = kept.values().stream().filter(each -> {
                final Instant last = reminded.getOrDefault(each.id(), each.changedAt());
                return last.isBefore(each.isWaiting() || each.contactedAt() == null ? quiet : followed);
            }).toList();
            found.forEach(each -> reminded.put(each.id(), now));
            return found;
        }

        @Override
        public int countArrivedSince(Instant when) {
            return (int) log.stream().filter(each -> !each.when().isBefore(when)
                    && (each.kind() == Kind.ASKED || each.kind() == Kind.REGISTERED)).count();
        }

        @Override
        public void log(WelcomeEvent event) {
            log.add(event);
        }
    }
}
