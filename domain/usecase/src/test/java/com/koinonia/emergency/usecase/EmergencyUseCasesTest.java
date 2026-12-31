package com.koinonia.emergency.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Community;
import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.Pastors.Pastor;
import com.koinonia.access.People;
import com.koinonia.emergency.model.Aid;
import com.koinonia.emergency.model.EmergencyEvent;
import com.koinonia.emergency.model.EmergencyException;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.Need;
import com.koinonia.notices.Notices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.Responders;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** EMR-01, EMR-02 and AT-19. */
class EmergencyUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final String PLACE = "Calle inventada 7";
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String NOT_RESPONSIBLE = "NOT_RESPONSIBLE";

    private final Map<String, UUID> accounts = new LinkedHashMap<>();
    private final Set<UUID> community = new LinkedHashSet<>();
    private final Set<UUID> trusted = new LinkedHashSet<>();
    private final Set<UUID> rescuers = new LinkedHashSet<>();
    private final Set<UUID> apart = new LinkedHashSet<>();
    private final Set<Purpose> granted = EnumSet.allOf(Purpose.class);
    private final List<String> sent = new ArrayList<>();
    private final InMemoryEmergencies stored = new InMemoryEmergencies();
    private Set<Purpose> lateConsents;
    private boolean adult = true;
    private Instant now = Instant.parse("2026-12-29T15:00:00Z");
    private LeadEmergencyUseCase lead;
    private FollowEmergencyUseCase follow;
    private GoToHelpUseCase go;

    @BeforeEach
    void aCommunity() {
        for (final String name : List.of("pastor", "super", "tere", "rosa", "leo", "luz", "ajeno", "visita")) {
            accounts.put(name, UUID.randomUUID());
        }
        community.addAll(accounts.values());
        community.remove(id("visita"));
        trusted.add(id("tere"));
        rescuers.addAll(List.of(id("leo"), id("luz")));
        final People people = fake(People.class, (method, given) -> switch (method) {
            case "caller" -> identity(id((String) given[0]));
            case "findAll" -> ((Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList();
            case "mayLook" -> community.contains(id((String) given[0]));
            default -> community.contains(given[0]);
        });
        final List<Pastor> pastors = List.of(new Pastor(id("pastor"), true), new Pastor(id("super"), false));
        final Pastors office = fake(Pastors.class, (method, given) -> "all".equals(method) ? pastors
                : pastors.stream().filter(each -> each.id().equals(id((String) given[0]))).findFirst()
                .orElseThrow(EmergencyException::onlyResponsible));
        final Responders responders = fake(Responders.class, (method, given) -> switch (method) {
            case "leaders" -> List.copyOf(trusted);
            case "helpers" -> List.copyOf(rescuers);
            default -> rescuers.contains(given[0]);
        });
        final Notices notices = (kind, whom) -> whom.forEach(each -> sent.add(kind + " " + nameOf(each)));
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
        final KeepEmergencyUseCase keep = new KeepEmergencyUseCase(people, office, responders,
                fake(Consents.class, (method, given) ->
                        "givenUntilCommit".equals(method) && lateConsents != null ? lateConsents : granted),
                fake(MinorRecords.class, (method, given) -> adult),
                fake(Safeguards.class, (method, given) -> apart.contains(given[0])), stored, stored, notices, clock);
        lead = new LeadEmergencyUseCase(keep, fake(Community.class, (method, given) -> List.copyOf(community)),
                stored, stored, DIRECT);
        follow = new FollowEmergencyUseCase(keep, stored, stored, DIRECT);
        go = new GoToHelpUseCase(keep, stored, stored, DIRECT);
    }

    @Test
    void onlyAPastorOrWhomTheyTrustAlertsTheCommunity() {
        for (final String other : List.of("rosa", "leo", "super", "visita")) {
            fails(NOT_RESPONSIBLE, () -> open(other));
        }
        assertThat(sent).isEmpty();
        open("tere");
        assertThat(sent).hasSize(6).allMatch(each -> each.startsWith("EMERGENCY "))
                .doesNotContain("EMERGENCY visita", "EMERGENCY tere");
        assertThat(lead.led("tere")).hasSize(1);
        assertThat(lead.led("pastor")).hasSize(1);
        open("pastor");
        assertThat(lead.led("tere")).hasSize(1);
        open("pastor");
        fails("TOO_MANY_EMERGENCIES", () -> open("pastor"));
    }

    @Test
    void theCommunityReadsWhatIsSaidButNeverWhoAskedForHelp() {
        final UUID id = open("pastor");
        lead.inform("pastor", id, "Eviten el puente", true, "Bomberos", null, false);
        ask(id);
        final FollowEmergencyUseCase.Current seen = follow.current("ajeno");
        assertThat(seen.open()).singleElement().satisfies(each -> {
            assertThat(each.bulletins()).hasSize(2);
            assertThat(each.answer()).isNull();
            assertThat(each.coming()).isFalse();
        });
        assertThat(seen.mayOpen()).isFalse();
        assertThat(follow.current("rosa").open().getFirst().answer().place()).isEqualTo(PLACE);
        fails("COMMUNITY_ONLY", () -> follow.current("visita"));
        for (final String other : List.of("ajeno", "leo", "super", "tere")) {
            fails(NOT_RESPONSIBLE, () -> lead.board(other, id));
        }
        assertThat(lead.board("pastor", id).answers()).hasSize(1);
        sent.clear();
        lead.inform("pastor", id, "Ya pueden volver", false, null, null, true);
        assertThat(sent).hasSize(6);
        fails(NOT_RESPONSIBLE, () -> lead.inform("ajeno", id, "Falsa alarma", false, null, null, true));
    }

    @Test
    void aPastorDecidesWhoElseSeesTheRequests() {
        final UUID id = open("pastor");
        fails("INVALID_EMERGENCY", () -> lead.letIn("pastor", id, id("ajeno")));
        fails(NOT_RESPONSIBLE, () -> lead.letIn("super", id, id("tere")));
        fails(NOT_RESPONSIBLE, () -> lead.letIn("tere", id, id("tere")));
        lead.letIn("pastor", id, id("tere"));
        lead.letIn("pastor", id, id("tere"));
        assertThat(lead.board("tere", id).trusted()).isEmpty();
        assertThat(lead.board("pastor", id).trusted()).containsExactly(id("tere"));
        sent.clear();
        ask(id);
        ask(id);
        assertThat(sent).containsExactly("EMERGENCY_HELP pastor", "EMERGENCY_HELP tere");
        trusted.clear();
        fails(NOT_RESPONSIBLE, () -> lead.board("tere", id));
        trusted.add(id("tere"));
        lead.takeOut("pastor", id, id("tere"));
        lead.takeOut("pastor", id, id("tere"));
        fails(NOT_RESPONSIBLE, () -> lead.board("tere", id));
    }

    @Test
    void thePlaceIsSeenOnlyWhileAllOfThemGo() {
        final UUID id = open("pastor");
        ask(id);
        fails("CANNOT_GO", () -> lead.send("pastor", id, id("rosa"), List.of(id("leo"), id("ajeno")), true));
        apart.add(id("leo"));
        fails("CANNOT_GO", () -> send(id));
        apart.clear();
        sent.clear();
        final UUID mission = send(id);
        assertThat(sent).containsExactly("EMERGENCY_TASK leo", "EMERGENCY_TASK luz");
        fails("ALREADY_SENT", () -> send(id));
        go.answer("leo", mission, true);
        assertThat(go.mine("leo")).singleElement().satisfies(each -> assertThat(each.accepted()).isTrue());
        assertThat(go.mine("ajeno")).isEmpty();
        fails(NOT_FOUND, () -> go.place("leo", mission));
        fails(NOT_FOUND, () -> go.answer("ajeno", mission, true));
        go.answer("luz", mission, true);
        assertThat(sent).contains("EMERGENCY_CHANGED rosa", "EMERGENCY_CHANGED leo");
        assertThat(follow.current("rosa").open().getFirst().coming()).isTrue();
        assertThat(go.place("leo", mission).place()).isEqualTo(PLACE);
        rescuers.remove(id("luz"));
        fails(NOT_FOUND, () -> go.place("leo", mission));
        rescuers.add(id("luz"));
        go.finish("luz", mission);
        fails(NOT_FOUND, () -> go.place("leo", mission));
        assertThat(stored.findAnswer(id, id("rosa")).orElseThrow().helped()).isTrue();
        fails("EMERGENCY_CHANGED", () -> send(id));
        assertThat(stored.events).extracting(EmergencyEvent::kind).contains(EmergencyEvent.Kind.PLACE_READ,
                EmergencyEvent.Kind.DONE);
    }

    @Test
    void whoeverCannotGoFreesTheRequest() {
        final UUID id = open("pastor");
        ask(id);
        final UUID first = send(id);
        sent.clear();
        go.answer("leo", first, false);
        assertThat(sent).containsExactly("EMERGENCY_CHANGED luz", "EMERGENCY_HELP pastor");
        final UUID second = send(id);
        lead.callOff("pastor", id, second);
        fails(NOT_FOUND, () -> lead.callOff("pastor", id, UUID.randomUUID()));
        final UUID third = send(id);
        go.answer("leo", third, true);
        go.answer("luz", third, true);
        sent.clear();
        lead.callOff("pastor", id, third);
        assertThat(sent).contains("EMERGENCY_CHANGED rosa");
        send(id);
        follow.sayWell("rosa", id, 1);
        assertThat(go.mine("leo")).isEmpty();
        ask(id);
        send(id);
        follow.forget("rosa", id);
        assertThat(go.mine("leo")).isEmpty();
        assertThat(stored.answers).isEmpty();
    }

    @Test
    void itClosesWithQuantitiesAndForgetsTheRestAMonthLater() {
        final UUID id = open("pastor");
        ask(id);
        follow.sayWell("ajeno", id, 4);
        follow.offer("luz", id, Set.of(Aid.HANDS), null);
        follow.offer("leo", id, Set.of(Aid.CAR), "Seis puestos");
        follow.withdrawOffer("leo", id);
        send(id);
        sent.clear();
        lead.avoid("pastor", id, "El puente", 1);
        assertThat(sent).containsExactly("EMERGENCY_CHANGED leo", "EMERGENCY_CHANGED luz");
        fails("EMERGENCY_CHANGED", () -> lead.close("pastor", id, 1));
        lead.close("pastor", id, 2);
        assertThat(stored.kept.get(id).summary()).satisfies(each -> {
            assertThat(each.safe()).isEqualTo(1);
            assertThat(each.asked()).isEqualTo(1);
            assertThat(each.helped()).isZero();
            assertThat(each.people()).isEqualTo(7);
            assertThat(each.offers()).isEqualTo(1);
        });
        assertThat(stored.missions.values()).noneMatch(Mission::isOpen);
        assertThat(follow.current("rosa").open()).isEmpty();
        assertThat(lead.board("pastor", id).helpers()).isEmpty();
        fails(NOT_FOUND, () -> ask(id));
        now = now.plus(Duration.ofDays(29));
        assertThat(lead.eraseOld()).isZero();
        now = now.plus(Duration.ofDays(2));
        assertThat(lead.eraseOld()).isEqualTo(1);
        assertThat(stored.answers).isEmpty();
        assertThat(stored.offers).isEmpty();
        assertThat(stored.missions).isEmpty();
        assertThat(lead.led("pastor").getFirst().summary().people()).isEqualTo(7);
    }

    @Test
    void takingTheConsentAwayForgetsThatPerson() {
        final UUID id = open("pastor");
        ask(id);
        send(id);
        sent.clear();
        follow.erase(id("leo"));
        assertThat(sent).containsExactly("EMERGENCY_CHANGED luz", "EMERGENCY_HELP pastor");
        assertThat(stored.missions).isEmpty();
        send(id);
        follow.erase(id("rosa"));
        assertThat(stored.answers).isEmpty();
        assertThat(stored.missions).isEmpty();
        follow.erase(id("ajeno"));
    }

    @Test
    void anAdultWhoLetsTheChurchKeepTheirDataAnswers() {
        final UUID id = open("pastor");
        adult = false;
        assertThat(follow.current("rosa").need()).isEqualTo(KeepEmergencyUseCase.Need.ADULT);
        fails("NOT_READY", () -> ask(id));
        adult = true;
        granted.clear();
        assertThat(follow.current("rosa").need()).isEqualTo(KeepEmergencyUseCase.Need.CONSENT);
        fails("NOT_READY", () -> follow.sayWell("rosa", id, 1));
    }

    @Test
    void whoStopsBeingAbleToGoIsNotSent() {
        final UUID id = open("pastor");
        ask(id);
        community.remove(id("luz"));
        fails("CANNOT_GO", () -> send(id));
        assertThat(lead.board("pastor", id).helpers()).containsExactly(id("leo"));
        community.add(id("luz"));
        adult = false;
        fails("CANNOT_GO", () -> send(id));
        assertThat(lead.board("pastor", id).helpers()).isEmpty();
        adult = true;
        fails("CANNOT_GO", () -> lead.send("pastor", id, id("rosa"), List.of(id("rosa"), id("leo")), true));
        final UUID mission = send(id);
        community.remove(id("leo"));
        fails("COMMUNITY_ONLY", () -> go.place("leo", mission));
        fails(NOT_FOUND, () -> go.place("luz", mission));
    }

    @Test
    void whoLeavesTheCommunityStopsLeading() {
        final UUID id = open("tere");
        assertThat(lead.board("tere", id).pastor()).isFalse();
        assertThat(follow.current("tere").mayOpen()).isTrue();
        community.remove(id("tere"));
        fails(NOT_RESPONSIBLE, () -> lead.board("tere", id));
        fails(NOT_RESPONSIBLE, () -> open("tere"));
        sent.clear();
        ask(id);
        assertThat(sent).containsExactly("EMERGENCY_HELP pastor");
        fails("INVALID_EMERGENCY", () -> lead.letIn("pastor", id, id("tere")));
    }

    @Test
    void theConsentIsCheckedAgainWhenSaving() {
        final UUID id = open("pastor");
        lateConsents = Set.of();
        fails("NOT_READY", () -> ask(id));
        fails("NOT_READY", () -> follow.offer("luz", id, Set.of(Aid.HANDS), null));
        assertThat(stored.answers).isEmpty();
        assertThat(stored.offers).isEmpty();
    }

    private UUID open(String who) {
        return lead.open(who, "Creciente del río", "Alfonso López", null, "Cuiden a los niños. Peligro: 123");
    }

    private void ask(UUID id) {
        follow.askHelp("rosa", id, Set.of(Need.FOOD), 3, PLACE, "Segundo piso");
    }

    private UUID send(UUID id) {
        lead.send("pastor", id, id("rosa"), List.of(id("leo"), id("luz")), true);
        return stored.missions.values().stream().filter(Mission::isOpen).findFirst().orElseThrow().id();
    }

    private UUID id(String name) {
        return accounts.get(name);
    }

    private String nameOf(UUID id) {
        return accounts.entrySet().stream().filter(each -> each.getValue().equals(id)).findFirst().orElseThrow()
                .getKey();
    }

    private Identity identity(UUID id) {
        return new Identity(id, nameOf(id), "code");
    }

    private static void fails(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static <T> T fake(Class<T> type, Answers answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, given) -> answers.to(method.getName(), given)));
    }

    private interface Answers {
        Object to(String method, Object[] given);
    }
}
