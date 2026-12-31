package com.koinonia.learning.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Supervision;
import com.koinonia.family.Ward;
import com.koinonia.learning.model.Area;
import com.koinonia.learning.model.LearningException;
import com.koinonia.learning.model.Mentoring.Status;
import com.koinonia.learning.model.Mentoring.Terms;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.WorkshopDetails;
import com.koinonia.notices.Notices;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.Teachers;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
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

/** COL-04, COL-02 and AT-18. */
class LearningUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 9, 0);
    private static final Terms TERMS = new Terms("Aprender Excel", 4);
    private static final String REASON = "Falta el lugar";
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String NOT_READY = "NOT_READY";
    private static final String BOSS = "superadmin";
    private static final String CHANGED = "LEARNING_CHANGED";
    private static final String MINORS = "NOT_FOR_MINORS";

    private final Map<String, UUID> accounts = new LinkedHashMap<>();
    private final Set<UUID> community = new LinkedHashSet<>();
    private final Set<UUID> teachers = new LinkedHashSet<>();
    private final Set<UUID> apart = new LinkedHashSet<>();
    private final Set<UUID> hidden = new LinkedHashSet<>();
    private final Set<Purpose> granted = EnumSet.allOf(Purpose.class);
    private final List<String> sent = new ArrayList<>();
    private final InMemoryLearning stored = new InMemoryLearning();
    private final Ward sofia = new Ward(UUID.randomUUID(), "Sofía");
    private List<Ward> wards = List.of(sofia);
    private Set<Purpose> lateConsents;
    private boolean adult = true;
    private boolean phones = true;
    private Instant now = Instant.parse("2026-12-29T15:00:00Z");
    private StartLearningUseCase start;
    private WorkshopsUseCase workshops;
    private MentorsUseCase mentors;
    private ReviewLearningUseCase review;
    private ForgetLearningUseCase forget;

    @BeforeEach
    void aCommunity() {
        for (final String name : List.of("pastor", "secre", "leo", "ana", "luz", "beto", "visita", BOSS)) {
            accounts.put(name, UUID.randomUUID());
        }
        community.addAll(accounts.values());
        community.remove(id("visita"));
        final People people = fake(People.class, (method, given) -> switch (method) {
            case "caller" -> identity(id((String) given[0]));
            case "findAll" -> ((Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList();
            case "mayLook" -> community.contains(id((String) given[0]));
            default -> community.contains(given[0]);
        });
        final List<Identity> officers = List.of(identity(id("pastor")), identity(id("secre")));
        final NeedsOffice office = fake(NeedsOffice.class, (method, given) -> switch (method) {
            case "officers" -> officers;
            case "isOfficer" -> officers.contains(identity(id((String) given[0])));
            default -> officers.stream().filter(each -> each.id().equals(id((String) given[0]))).findFirst()
                    .orElseThrow(LearningException::onlyCommunity);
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
        final KeepLearningUseCase keep = new KeepLearningUseCase(people, office,
                fake(Consents.class, (method, given) ->
                        "givenUntilCommit".equals(method) && lateConsents != null ? lateConsents : granted),
                fake(MinorRecords.class, (method, given) -> adult),
                account -> account.equals(id("ana")) ? wards : List.of(),
                fake(Teachers.class, (method, given) -> teachers.contains(given[0])),
                fake(Safeguards.class, (method, given) -> "areApart".equals(method)
                        ? apart.contains(given[0]) && apart.contains(given[1]) : hidden.contains(given[0])),
                stored, notices, clock);
        final Quotas quotas = fake(Quotas.class, (method, given) -> null);
        final CommunityProfiles profiles = fake(CommunityProfiles.class,
                (method, given) -> phones ? Optional.of("300 " + nameOf((UUID) given[0])) : Optional.empty());
        start = new StartLearningUseCase(keep);
        workshops = new WorkshopsUseCase(keep, quotas, stored, DIRECT);
        mentors = new MentorsUseCase(keep, quotas, profiles, stored.people(), DIRECT);
        final Supervision supervision = fake(Supervision.class, (method, given) -> {
            if (!BOSS.equals(given[0])) {
                throw LearningException.onlyCommunity();
            }
            return null;
        });
        review = new ReviewLearningUseCase(keep, supervision, workshops, mentors, stored, stored.people(), DIRECT);
        forget = new ForgetLearningUseCase(keep, workshops, mentors, stored, stored.people(), DIRECT);
    }

    @Test
    void theOfficeReadsItBeforeTheCommunity() {
        workshops.propose("leo", details(1, false));
        final UUID id = stored.workshops.keySet().iterator().next();
        assertThat(sent).containsExactly("LEARNING_WAITING pastor", "LEARNING_WAITING secre");
        assertThat(workshops.list("ana")).isEmpty();
        assertThat(workshops.list("leo")).singleElement().matches(WorkshopsUseCase.Shown::mine);
        fails(NOT_FOUND, () -> workshops.signUp("ana", id, null));
        assertThat(review.board("secre").names()).containsKey(id("leo"));

        review.decideWorkshop("secre", id, false, REASON, 1);
        workshops.edit("leo", id, details(2, false), 2);
        fails(NOT_FOUND, () -> workshops.edit("ana", id, details(2, false), 3));
        review.decideWorkshop("secre", id, true, null, 3);
        assertThat(sent).contains("LEARNING_ANSWERED leo");
        assertThat(workshops.list("ana")).singleElement().matches(each -> each.open() && each.free() == 2);
        fails("COMMUNITY_ONLY", () -> workshops.list("visita"));
        fails("COMMUNITY_ONLY", () -> review.board("ana"));
    }

    @Test
    void whoRunsThePlatformOnlyTakesBackWhatIsPublished() {
        final UUID id = open(3, false);
        workshops.signUp("ana", id, null);
        sent.clear();
        fails("COMMUNITY_ONLY", () -> review.removeWorkshop("secre", id, REASON));
        review.removeWorkshop(BOSS, id, REASON);
        assertThat(sent).containsExactly("WORKSHOP_CHANGED ana", "LEARNING_ANSWERED leo");
        fails(NOT_FOUND, () -> review.removeWorkshop(BOSS, id, REASON));

        mentor("leo", 3, false);
        final UUID running = ask("ana", null);
        mentors.answer("leo", running, TERMS, true, 1);
        fails("COMMUNITY_ONLY", () -> review.removeMentor("secre", id("leo"), REASON));
        review.removeMentor(BOSS, id("leo"), REASON);
        assertThat(mentors.list("ana")).isEmpty();
        assertThat(stored.mentorings.get(running).isActive()).isTrue();
        fails(NOT_FOUND, () -> review.removeMentor(BOSS, id("leo"), REASON));
    }

    @Test
    void nobodyDecidesAboutWhatIsTheirs() {
        workshops.propose("secre", details(1, false));
        final UUID id = stored.workshops.keySet().iterator().next();
        fails("OWN_PROPOSAL", () -> review.decideWorkshop("secre", id, true, null, 1));
        review.decideWorkshop("pastor", id, true, null, 1);
        mentors.offer("pastor", Set.of(Area.WORK), "Ayudo a buscar empleo", 1, false);
        fails("OWN_PROPOSAL", () -> review.decideMentor("pastor", id("pastor"), true, null, 1));
        fails(NOT_FOUND, () -> review.decideMentor("pastor", id("ana"), true, null, 1));
    }

    @Test
    void whenSomeoneLeavesTheNextOneIsIn() {
        final UUID id = open(1, false);
        workshops.signUp("ana", id, null);
        workshops.signUp("luz", id, null);
        workshops.signUp("beto", id, null);
        fails("ALREADY_THERE", () -> workshops.signUp("luz", id, null));
        fails("ALREADY_THERE", () -> workshops.signUp("leo", id, null));
        assertThat(workshops.list("beto").getFirst()).matches(each -> each.free() == 0 && each.waiting() == 2
                && each.own().getFirst().waiting() == 2);
        assertThat(workshops.guests("leo", id)).extracting(each -> each.adult().displayName() + each.waiting())
                .containsExactly("anafalse", "luztrue", "betotrue");
        fails(NOT_FOUND, () -> workshops.guests("ana", id));
        assertThat(review.guests("secre", id)).hasSize(3);
        assertThat(review.board("secre").seats()).containsEntry(id, 3);

        final UUID place = stored.seats.getFirst().id();
        fails(NOT_FOUND, () -> workshops.leave("luz", id, place));
        sent.clear();
        workshops.leave("ana", id, place);
        assertThat(sent).containsExactly("WORKSHOP_CHANGED luz");
        workshops.leave("beto", id, stored.seats.getLast().id());
        assertThat(sent).hasSize(1);
        now = now.plus(Duration.ofDays(12));
        workshops.leave("luz", id, stored.seats.getFirst().id());
        assertThat(sent).hasSize(1);
        fails(NOT_FOUND, () -> workshops.signUp("ana", id, null));
    }

    @Test
    void whoSignedUpKnowsThatItWasCancelled() {
        final UUID id = open(3, false);
        workshops.signUp("ana", id, null);
        sent.clear();
        review.decideWorkshop("secre", id, false, REASON, 2);
        assertThat(sent).containsExactly("WORKSHOP_CHANGED ana", "LEARNING_ANSWERED leo");
        assertThat(workshops.list("ana")).singleElement()
                .matches(each -> each.workshop().status() == Review.CANCELLED && !each.open());
        assertThat(workshops.list("luz")).isEmpty();

        final UUID other = open(3, false);
        workshops.cancel("leo", other, REASON, 2);
        fails(CHANGED, () -> workshops.cancel("leo", other, REASON, 3));
        fails(NOT_FOUND, () -> workshops.cancel("ana", other, REASON, 3));
    }

    @Test
    void aMinorOnlyComesWithWhoRepresentsThemAndWithSomeoneAllowed() {
        fails(MINORS, () -> workshops.propose("leo", details(5, true)));
        final UUID adults = open(5, false);
        fails("INVALID_LEARNING", () -> workshops.signUp("ana", adults, sofia.id()));
        teachers.add(id("leo"));
        workshops.propose("leo", details(5, true));
        final UUID id = last();
        teachers.clear();
        fails(MINORS, () -> review.decideWorkshop("secre", id, true, null, 1));
        teachers.add(id("leo"));
        review.decideWorkshop("secre", id, true, null, 1);
        fails(NOT_FOUND, () -> workshops.signUp("luz", id, sofia.id()));
        workshops.signUp("ana", id, sofia.id());
        fails("ALREADY_THERE", () -> workshops.signUp("ana", id, sofia.id()));
        workshops.signUp("ana", id, null);
        assertThat(workshops.guests("leo", id)).extracting(WorkshopsUseCase.Guest::minorName)
                .containsExactly("Sofía", null);
        teachers.clear();
        fails(MINORS, () -> workshops.signUp("ana", id, sofia.id()));
        assertThat(workshops.list("luz")).allMatch(each -> !each.minors());
        assertThat(start.start("ana").wards()).containsExactly(sofia);
        assertThat(start.start("ana").office()).isFalse();
    }

    @Test
    void onlyVerifiedAdultsWithConsentTakePart() {
        final UUID id = open(5, false);
        fails("COMMUNITY_ONLY", () -> workshops.signUp("visita", id, null));
        adult = false;
        fails(NOT_READY, () -> workshops.signUp("ana", id, null));
        assertThat(start.start("ana").need()).isEqualTo(KeepLearningUseCase.Need.ADULT);
        adult = true;
        assertThat(start.start("ana").need()).isNull();
        lateConsents = Set.of();
        fails(NOT_READY, () -> workshops.signUp("ana", id, null));
        granted.clear();
        fails(NOT_READY, () -> workshops.propose("ana", details(1, false)));
    }

    @Test
    void whoIsBlockedOrHiddenIsNotSeen() {
        final UUID id = open(5, false);
        mentor("leo", 2, false);
        apart.addAll(List.of(id("leo"), id("ana")));
        assertThat(workshops.list("ana")).isEmpty();
        assertThat(mentors.list("ana")).isEmpty();
        fails(NOT_FOUND, () -> workshops.signUp("ana", id, null));
        fails(NOT_FOUND, () -> ask("ana", null));
        assertThat(workshops.list("luz")).hasSize(1);
        hidden.add(id("leo"));
        assertThat(workshops.list("luz")).isEmpty();
    }

    @Test
    void nobodyFillsTheListWithWorkshops() {
        for (int each = 0; each < 5; each++) {
            workshops.propose("leo", details(1, false));
        }
        fails("FULL", () -> workshops.propose("leo", details(1, false)));
        now = now.plus(Duration.ofDays(30));
        workshops.propose("leo", new WorkshopDetails("Pan casero", "Una mañana para aprender", "Salón 2",
                START.plusMonths(3), START.plusMonths(3).plusHours(2), 1, false));
    }

    @Test
    void bothAgreeAndThePhoneIsSeenOnlyWhileItLasts() {
        mentor("leo", 1, false);
        assertThat(mentors.list("ana")).singleElement().matches(each -> each.free() == 1 && !each.minors());
        assertThat(mentors.list("leo")).isEmpty();
        assertThat(mentors.own("leo")).isPresent();
        sent.clear();
        final UUID id = ask("ana", null);
        assertThat(sent).containsExactly("MENTORING_ASKED leo");
        fails("ALREADY_THERE", () -> ask("ana", null));
        final UUID other = ask("luz", null);
        assertThat(own("leo", id).phone()).isNull();
        fails(NOT_FOUND, () -> mentors.answer("luz", id, TERMS, true, 1));

        final Terms shorter = new Terms("Aprender Excel", 2);
        mentors.answer("leo", id, shorter, false, 1);
        assertThat(own("ana", id).mentoring().status()).isEqualTo(Status.PROPOSED);
        mentors.answer("ana", id, shorter, true, 2);
        assertThat(own("leo", id)).matches(each -> each.guiding() && "300 ana".equals(each.phone()));
        assertThat(own("ana", id).phone()).isNull();
        fails("FULL", () -> mentors.answer("leo", other, TERMS, true, 1));
        fails("FULL", () -> ask("beto", null));
        apart.addAll(List.of(id("leo"), id("ana")));
        assertThat(mentors.mentorings("ana")).isEmpty();
        apart.clear();
        community.remove(id("ana"));
        assertThat(own("leo", id)).matches(each -> each.paused() && each.phone() == null);
        community.add(id("ana"));

        mentors.close("ana", id, 3);
        assertThat(own("leo", id)).matches(each -> each.phone() == null && !each.paused());
        fails(NOT_FOUND, () -> mentors.close("beto", other, 1));
        fails(NOT_FOUND, () -> mentors.close("beto", UUID.randomUUID(), 1));
        phones = false;
        fails(NOT_READY, () -> mentors.answer("leo", other, TERMS, true, 1));
    }

    @Test
    void theMentorOfAMinorOnlyMeetsTheAdult() {
        mentor("leo", 2, false);
        fails("INVALID_LEARNING", () -> ask("ana", sofia.id()));
        fails(MINORS, () -> mentors.offer("leo", Set.of(Area.STUDY), "Ayudo con tareas", 2, true));
        teachers.add(id("leo"));
        mentor("leo", 2, true);
        fails(NOT_FOUND, () -> ask("luz", sofia.id()));
        final UUID id = ask("ana", sofia.id());
        mentors.answer("leo", id, TERMS, true, 1);
        assertThat(own("leo", id)).matches(each -> "ana".equals(each.other().displayName())
                && "Sofía".equals(each.minorName()) && "300 ana".equals(each.phone()));
        assertThat(own("ana", id).phone()).isEqualTo("300 leo");

        teachers.clear();
        assertThat(own("leo", id)).matches(each -> each.paused() && each.phone() == null);
        assertThat(review.board("secre").paused()).containsExactly(id);
        assertThat(mentors.list("luz")).allMatch(each -> !each.minors());
        teachers.add(id("leo"));
        wards = List.of();
        assertThat(own("leo", id).paused()).isTrue();
    }

    @Test
    void theOfficeTakesAMentorBackAndStopsAMentoring() {
        mentor("leo", 3, false);
        final UUID running = ask("ana", null);
        mentors.answer("leo", running, TERMS, true, 1);
        final UUID waiting = ask("luz", null);
        sent.clear();
        review.decideMentor("secre", id("leo"), false, REASON, 2);
        assertThat(sent).containsExactly("MENTORING_CHANGED leo", "MENTORING_CHANGED luz", "LEARNING_ANSWERED leo");
        assertThat(stored.mentorings.get(waiting).status()).isEqualTo(Status.DECLINED);
        assertThat(stored.mentorings.get(running).isActive()).isTrue();
        assertThat(review.board("secre").mentors()).isEmpty();
        review.stopMentoring("secre", running);
        assertThat(stored.mentorings.get(running).status()).isEqualTo(Status.ENDED);
        fails(CHANGED, () -> review.stopMentoring("secre", running));

        teachers.add(id("luz"));
        mentors.offer("luz", Set.of(Area.TRADE), "Enseño costura", 1, true);
        teachers.clear();
        fails(MINORS, () -> review.decideMentor("secre", id("luz"), true, null, 1));
        stored.late = true;
        fails(CHANGED, () -> mentors.offer("luz", Set.of(Area.TRADE), "Enseño costura", 1, false));
    }

    @Test
    void nobodyAsksEveryone() {
        for (final String each : List.of("leo", "luz", "beto", "pastor")) {
            mentor(each, 2, false);
        }
        for (final String each : List.of("leo", "luz", "beto")) {
            mentors.ask("ana", id(each), null, TERMS, false);
        }
        fails("FULL", () -> mentors.ask("ana", id("pastor"), null, TERMS, false));
        mentors.withdraw("leo");
        assertThat(sent).contains("MENTORING_CHANGED ana");
        fails(NOT_FOUND, () -> mentors.withdraw("leo"));
        mentors.ask("ana", id("pastor"), null, TERMS, false);
        final UUID toLuz = stored.mentorings.values().stream().filter(each -> each.mentorId().equals(id("luz")))
                .findFirst().orElseThrow().id();
        mentors.offer("luz", Set.of(Area.STUDY), "Ayudo con inglés", 1, false);
        fails(NOT_READY, () -> mentors.answer("luz", toLuz, TERMS, false, 1));
    }

    @Test
    void withoutConsentNothingStays() {
        final UUID id = open(1, false);
        workshops.signUp("ana", id, null);
        workshops.signUp("luz", id, null);
        mentor("leo", 2, false);
        ask("ana", null);
        sent.clear();
        forget.erase(id("ana"));
        assertThat(sent).containsExactly("WORKSHOP_CHANGED luz", "MENTORING_CHANGED leo");
        assertThat(stored.mentorings).isEmpty();
        sent.clear();
        forget.erase(id("leo"));
        assertThat(sent).containsExactly("WORKSHOP_CHANGED luz");
        assertThat(stored.workshops).isEmpty();
        assertThat(stored.mentors).isEmpty();
        workshops.propose("beto", details(1, false));
        sent.clear();
        forget.erase(id("beto"));
        assertThat(sent).isEmpty();
    }

    @Test
    void whatIsOverClosesAndSixMonthsLaterIsForgotten() {
        mentor("leo", 2, false);
        final UUID id = ask("ana", null);
        assertThat(forget.closeOld()).isZero();
        now = now.plus(Duration.ofDays(31));
        assertThat(forget.closeOld()).isOne();
        assertThat(stored.mentorings.get(id).status()).isEqualTo(Status.DECLINED);
        now = Instant.parse("2027-08-29T15:00:00Z");
        assertThat(forget.forgetOld()).isEqualTo(2);
        assertThat(stored.forgotten).containsOnly(Instant.parse("2027-02-28T15:00:00Z"));
    }

    private UUID open(int capacity, boolean minors) {
        workshops.propose("leo", details(capacity, minors));
        final UUID id = last();
        review.decideWorkshop("secre", id, true, null, 1);
        return id;
    }

    private UUID last() {
        return List.copyOf(stored.workshops.keySet()).getLast();
    }

    private void mentor(String who, int places, boolean minors) {
        mentors.offer(who, Set.of(Area.STUDY), "Ayudo con Excel", places, minors);
        review.decideMentor("secre", id(who), true, null, stored.mentors.get(id(who)).version());
    }

    private UUID ask(String who, UUID minor) {
        mentors.ask(who, id("leo"), minor, TERMS, true);
        return List.copyOf(stored.mentorings.keySet()).getLast();
    }

    private MentorsUseCase.Own own(String who, UUID id) {
        return mentors.mentorings(who).stream().filter(each -> each.mentoring().id().equals(id)).findFirst()
                .orElseThrow();
    }

    private static WorkshopDetails details(int capacity, boolean minors) {
        return new WorkshopDetails("Pan casero", "Una mañana para aprender", "Salón 2", START, START.plusHours(3),
                capacity, minors);
    }

    private UUID id(String name) {
        return accounts.get(name);
    }

    private String nameOf(UUID id) {
        return accounts.entrySet().stream().filter(each -> each.getValue().equals(id)).findFirst().orElseThrow()
                .getKey();
    }

    private Identity identity(UUID id) {
        return new Identity(id, nameOf(id), "00000000");
    }

    private static void fails(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(DomainException.class).extracting("code").isEqualTo(code);
    }

    private static <T> T fake(Class<T> type, Answers answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, given) -> answers.to(method.getName(), given)));
    }

    private interface Answers {
        Object to(String method, Object[] given);
    }
}
