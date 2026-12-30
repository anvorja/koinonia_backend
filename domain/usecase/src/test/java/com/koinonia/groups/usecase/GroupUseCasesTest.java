package com.koinonia.groups.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.access.Quotas;
import com.koinonia.groups.GroupDemand;
import com.koinonia.groups.HomeAreas;
import com.koinonia.groups.HomePlanning;
import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.Attendance;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import com.koinonia.groups.model.GroupStatus;
import com.koinonia.groups.model.HomeOffer;
import com.koinonia.groups.model.HomeOfferEvent;
import com.koinonia.groups.model.Meeting;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.Wish;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.HomeOfferRepository;
import com.koinonia.groups.model.gateways.InterestRepository;
import com.koinonia.groups.model.gateways.MeetingRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.groups.usecase.ProposeGroupsUseCase.Home;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.MinorRecord;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GroupUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final String PLACE = "Calle falsa 123";
    private static final Home OWN_HOME = new Home(null, PLACE);

    private final Church church = new Church();
    private final Groups groups = new Groups();
    private final Members members = new Members();
    private final Meetings meetings = new Meetings();
    private final SentNotices notices = new SentNotices();
    private final Moment clock = new Moment(Instant.parse("2026-12-27T15:00:00Z"));
    private final EnterGroupsUseCase enter = new EnterGroupsUseCase(church, church, church, church, church, church);
    private final Interests interests = new Interests();
    private final Homes homes = new Homes();
    private final MeetMatesUseCase mates = new MeetMatesUseCase(church, groups, members);
    private final WantGroupUseCase want = new WantGroupUseCase(enter, mates, church, groups, members, interests,
            DIRECT, clock);
    private final HomeAreas areas = accounts -> accounts.stream()
            .collect(Collectors.toMap(each -> each, each -> "San Antonio"));
    private final PlanHomesUseCase plan = new PlanHomesUseCase(enter, church, want, areas, groups, members, homes,
            interests, notices, DIRECT, clock);
    /** Everyone who waits lives near. */
    private final TellSeekersUseCase tell = new TellSeekersUseCase((host, stepFree) -> want.interested(), plan);
    private final ProposeGroupsUseCase propose = new ProposeGroupsUseCase(enter, church, groups, members, plan,
            notices, DIRECT, clock);
    private final HostGroupsUseCase host = new HostGroupsUseCase(enter, church, groups, notices, DIRECT, clock);
    private final ReviewGroupsUseCase review = new ReviewGroupsUseCase(enter, church, groups, members, tell,
            notices, DIRECT, clock);
    private final JoinGroupsUseCase join = new JoinGroupsUseCase(enter, church, groups, members, notices, DIRECT,
            clock);
    private final LeadMembersUseCase lead = new LeadMembersUseCase(enter, church, groups, members, interests,
            notices, DIRECT, clock);
    private final EraseGroupsUseCase erase = new EraseGroupsUseCase(groups, members, meetings, interests, homes,
            mates, church, clock);
    private final OrganizeMeetingsUseCase organize = new OrganizeMeetingsUseCase(enter, church, mates, groups,
            members, meetings, notices, DIRECT, clock);
    private final SuperviseGroupsUseCase supervise = new SuperviseGroupsUseCase(enter, church, groups, members,
            notices, DIRECT, clock);
    private final OfferHomeUseCase offer = new OfferHomeUseCase(enter, church, areas, homes, notices, DIRECT, clock);
    private final ReviewHomesUseCase reviewHomes = new ReviewHomesUseCase(enter, church, areas, homes, notices,
            DIRECT, clock);
    private UUID ana;
    private UUID beto;
    private UUID carla;
    private UUID pastor;

    @BeforeEach
    void aCommunityWithAPastor() {
        ana = church.add("ana");
        beto = church.add("beto");
        carla = church.add("carla");
        pastor = church.add("pastor");
        church.approvers.add(pastor);
    }

    @Test
    void onlyVerifiedAdultsThatLetTheChurchKeepTheirDataTakePart() {
        church.outside.add(ana);
        refused("COMMUNITY_ONLY", () -> join.board("ana"));
        refused("COMMUNITY_ONLY", () -> propose.propose("ana", details("Norte", 2), OWN_HOME));
        church.outside.clear();
        church.silent.add(ana);
        assertThat(join.board("ana").need()).isEqualTo(EnterGroupsUseCase.Need.CONSENT);
        refused("NOT_READY", () -> propose.propose("ana", details("Norte", 2), OWN_HOME));
        church.silent.clear();
        church.minors.add(ana);
        assertThat(join.board("ana").need()).isEqualTo(EnterGroupsUseCase.Need.ADULT);
        refused("NOT_READY", () -> propose.propose("ana", details("Norte", 2), OWN_HOME));
        church.minors.clear();
        assertThat(join.board("ana").need()).isNull();
    }

    @Test
    void whoWaitsForAGroupStopsWaitingWhenTheyEnterOne() {
        church.silent.add(beto);
        refused("NOT_READY", () -> want.ask("beto", null));
        church.silent.clear();
        want.ask("beto", null);
        want.ask("beto", null);
        assertThat(want.wish("beto")).contains(new Wish(clock.instant(), false, false));
        assertThat(want.interested()).containsExactly(beto);
        // Who may not take part any more is not counted.
        church.outside.add(beto);
        assertThat(want.interested()).isEmpty();
        church.outside.clear();
        final UUID id = propose.propose("ana", details("Norte", 2), OWN_HOME).id();
        assertThat(want.open()).isEmpty();
        review.approve("pastor", id, 1);
        assertThat(want.open()).extracting(GroupDemand.Open::free).containsExactly(2);
        refused("ALREADY_IN_GROUP", () -> want.ask("ana", null));
        join.ask("beto", id, null);
        lead.answer("ana", id, beto, true);
        assertThat(want.wish("beto")).isEmpty();
        assertThat(want.open()).extracting(GroupDemand.Open::free).containsExactly(1);
    }

    @Test
    void whoWaitsSaysWhatTheyNeedWithoutSayingWhy() {
        want.ask("beto", new WantGroupUseCase.Needs(true, true));
        want.ask("beto", null);
        assertThat(want.wish("beto")).contains(new Wish(clock.instant(), true, true));
        want.ask("beto", new WantGroupUseCase.Needs(false, true));
        assertThat(want.wish("beto")).contains(new Wish(clock.instant(), false, true));
    }

    @Test
    void aHomeIsOfferedFreelyAndAPastorApprovesIt() {
        church.minors.add(ana);
        refused("NOT_READY", () -> offer.offer("ana", home(10), true, null));
        church.minors.clear();
        assertThat(offer.own("ana").offer()).isNull();
        refused("INVALID_GROUP", () -> offer.offer("ana", home(10), false, null));
        offer.offer("ana", home(10), true, null);
        assertThat(offer.own("ana").area()).isEqualTo("San Antonio");
        assertThat(told(NoticeKind.HOME_OFFER_WAITING)).containsExactly(pastor);
        refused("OFFER_CHANGED", () -> offer.offer("ana", home(10), true, null));
        // The one who runs the platform reads it, and does not decide.
        church.watchers.add(carla);
        final UUID id = homes.findByAccount(ana).orElseThrow().id();
        assertThat(reviewHomes.board("carla").decides()).isFalse();
        refused("PASTORS_ONLY", () -> reviewHomes.approve("carla", id, 1));
        final ReviewHomesUseCase.Offered read = reviewHomes.board("pastor").offers().getFirst();
        assertThat(read.host().displayName()).isEqualTo("ana");
        assertThat(read.area()).isEqualTo("San Antonio");
        refused("OFFER_CHANGED", () -> reviewHomes.approve("pastor", id, 2));
        reviewHomes.approve("pastor", id, 1);
        assertThat(told(NoticeKind.HOME_OFFER_ANSWERED)).containsExactly(ana);
        refused("OFFER_CHANGED", () -> reviewHomes.approve("pastor", id, 2));
        // Another capacity is another home for the pastor, who is told once.
        offer.offer("ana", home(12), true, 2);
        offer.offer("ana", home(14), true, 3);
        assertThat(told(NoticeKind.HOME_OFFER_WAITING)).containsExactly(pastor, pastor);
        reviewHomes.giveBack("pastor", id, "Hablemos primero", 4);
        assertThat(offer.own("ana").offer().note()).isEqualTo("Hablemos primero");
        assertThat(homes.done).containsExactly(HomeOfferEvent.Kind.OFFERED, HomeOfferEvent.Kind.APPROVED,
                HomeOfferEvent.Kind.CHANGED, HomeOfferEvent.Kind.CHANGED, HomeOfferEvent.Kind.RETURNED);
        refused("NOT_FOUND", () -> reviewHomes.approve("pastor", UUID.randomUUID(), 1));
    }

    @Test
    void nobodyApprovesTheirOwnHomeNorThatOfWhoLeft() {
        offer.offer("pastor", home(10), true, null);
        assertThat(told(NoticeKind.HOME_OFFER_WAITING)).isEmpty();
        final UUID own = homes.findByAccount(pastor).orElseThrow().id();
        assertThat(reviewHomes.board("pastor").offers().getFirst().own()).isTrue();
        refused("OWN_HOME", () -> reviewHomes.approve("pastor", own, 1));
        offer.offer("ana", home(10), true, null);
        final UUID id = homes.findByAccount(ana).orElseThrow().id();
        church.silent.add(ana);
        refused("OFFER_CHANGED", () -> reviewHomes.approve("pastor", id, 1));
        church.outside.add(ana);
        refused("OFFER_CHANGED", () -> reviewHomes.approve("pastor", id, 1));
        assertThat(reviewHomes.board("pastor").offers()).hasSize(1);
    }

    @Test
    void aHomeIsPausedOrWithdrawnWithoutReasons() {
        refused("NOT_FOUND", () -> offer.pause("ana", true, 1));
        offer.offer("ana", home(10), true, null);
        offer.pause("ana", true, 1);
        refused("OFFER_CHANGED", () -> offer.pause("ana", true, 2));
        assertThat(offer.own("ana").offer().paused()).isTrue();
        offer.pause("ana", false, 2);
        offer.withdraw("ana");
        assertThat(homes.all).isEmpty();
        offer.offer("ana", home(10), true, null);
        erase.erase(ana);
        assertThat(homes.all).isEmpty();
    }

    private static HomeOffer.Terms home(int capacity) {
        return new HomeOffer.Terms(HomeOffer.Availability.ALWAYS, capacity, Set.of(DayOfWeek.FRIDAY),
                LocalTime.of(18, 0), LocalTime.of(21, 0), Rhythm.ONCE_A_MONTH, true, true, false,
                HomeOffer.Access.STAIRS, null, null);
    }

    private static final HomePlanning.Slot FRIDAYS = new HomePlanning.Slot(DayOfWeek.FRIDAY, LocalTime.of(19, 0),
            Rhythm.ONCE_A_MONTH);

    @Test
    void whoeverPlansOnlyFindsHomesThatWereOfferedAndFit() {
        offer.offer("ana", home(10), true, null);
        assertThat(plan.homes(FRIDAYS).fit()).isEmpty();
        assertThat(plan.homes(FRIDAYS).offered()).isZero();
        approved(ana);
        final HomePlanning.Home found = plan.homes(FRIDAYS).fit().getFirst();
        assertThat(found.host()).isEqualTo("ana");
        assertThat(found.capacity()).isEqualTo(8);
        assertThat(found.stepFree()).isFalse();
        for (final HomePlanning.Slot other : List.of(slot(DayOfWeek.MONDAY, 19, Rhythm.ONCE_A_MONTH),
                slot(DayOfWeek.FRIDAY, 17, Rhythm.ONCE_A_MONTH), slot(DayOfWeek.FRIDAY, 20, Rhythm.ONCE_A_MONTH),
                slot(DayOfWeek.FRIDAY, 19, Rhythm.EVERY_WEEK), slot(DayOfWeek.FRIDAY, 19, Rhythm.TWICE_A_MONTH))) {
            assertThat(plan.homes(other).fit()).isEmpty();
            assertThat(plan.homes(other).others()).containsExactly(ana);
        }
        assertThat(plan.alternatives(LocalTime.of(19, 0))).containsExactly(
                new HomePlanning.Fit(DayOfWeek.FRIDAY, Rhythm.ONCE_A_MONTH, 1),
                new HomePlanning.Fit(DayOfWeek.FRIDAY, Rhythm.LAST_WEEK, 1));
        church.minors.add(beto);
        assertThat(plan.mayBeInvited(List.of(ana, beto, carla))).containsExactly(carla);
        church.minors.clear();
        church.silent.add(ana);
        assertThat(plan.homes(FRIDAYS).offered()).isZero();
        church.silent.clear();
        offer.pause("ana", true, 2);
        assertThat(plan.homes(FRIDAYS).offered()).isZero();
    }

    @Test
    void aPlannedGroupAsksTheHostAndKeepsTheirLimits() {
        offer.offer("ana", home(10), true, null);
        approved(ana);
        final UUID id = homes.findByAccount(ana).orElseThrow().id();
        want.ask("carla", null);
        refused("PERSON_NOT_FOUND", () -> plan.prepare(id, FRIDAYS, "Grupo nuevo", "nadie", 12));
        church.apart.add(Set.of(ana, beto));
        refused("PERSON_NOT_FOUND", () -> plan.prepare(id, FRIDAYS, "Grupo nuevo", "beto", 12));
        church.apart.clear();
        plan.prepare(id, FRIDAYS, "Grupo nuevo", "beto", 12);
        assertThat(told(NoticeKind.GROUP_HOST_ASKED)).containsExactly(ana);
        final Group made = groups.findProposed().getFirst();
        assertThat(made.place()).isNull();
        assertThat(made.details().zone()).isEqualTo("San Antonio");
        assertThat(made.details().capacity()).isEqualTo(8);
        // Once a month is all they offered.
        refused("OFFER_CHANGED", () -> plan.prepare(id, FRIDAYS, "Otro grupo", "carla", 12));
        refused("NOT_FOUND", () -> plan.prepare(UUID.randomUUID(), FRIDAYS, "Otro grupo", "carla", 12));
        host.agree("ana", made.id(), PLACE);
        assertThat(told(NoticeKind.GROUP_NEAR)).isEmpty();
        review.approve("pastor", made.id(), 2);
        assertThat(told(NoticeKind.GROUP_NEAR)).containsExactly(carla);
        assertThat(plan.going()).singleElement().extracting(HomePlanning.Going::free).isEqualTo(8);
        assertThat(plan.tell(List.of(carla), made.id())).isZero();
        // The leader does not move it to a day that the home did not offer, nor makes it weekly.
        final Group.Details before = made.details();
        refused("INVALID_GROUP", () -> propose.edit("beto", made.id(), new Group.Details(before.name(),
                before.about(), before.zone(), DayOfWeek.MONDAY, before.time(), 8), 3));
        refused("INVALID_GROUP", () -> propose.edit("beto", made.id(), new Group.Details(before.name(),
                before.about(), before.zone(), before.day(), before.time(), 8, Rhythm.EVERY_WEEK), 3));
        propose.edit("beto", made.id(), new Group.Details(before.name(), "Leemos y oramos juntos", before.zone(),
                before.day(), LocalTime.of(18, 30), 8), 3);
        assertThat(groups.find(made.id()).orElseThrow().details().rhythm()).isEqualTo(Rhythm.ONCE_A_MONTH);
    }

    @Test
    void whoWaitsIsNotToldTwiceNorAboutSomeoneTheyBlocked() {
        want.ask("carla", new WantGroupUseCase.Needs(true, false));
        assertThat(plan.seekers()).containsEntry(carla, new HomePlanning.Needs(true, false));
        final UUID id = propose.propose("ana", details("Norte", 2), OWN_HOME).id();
        church.apart.add(Set.of(ana, carla));
        review.approve("pastor", id, 1);
        assertThat(told(NoticeKind.GROUP_NEAR)).isEmpty();
        church.apart.clear();
        assertThat(plan.tell(List.of(carla, beto), id)).isOne();
        assertThat(plan.tell(List.of(carla), id)).isZero();
        assertThat(plan.offers("ana")).isFalse();
    }

    private void approved(UUID account) {
        final HomeOffer waiting = homes.findByAccount(account).orElseThrow();
        reviewHomes.approve("pastor", waiting.id(), waiting.version());
    }

    private static HomePlanning.Slot slot(DayOfWeek day, int hour, Rhythm rhythm) {
        return new HomePlanning.Slot(day, LocalTime.of(hour, 0), rhythm);
    }

    @Test
    void theWishForAGroupIsForgottenInTime() {
        want.ask("beto", null);
        want.withdraw("beto");
        assertThat(interests.findAll()).isEmpty();
        want.ask("beto", null);
        erase.erase(beto);
        assertThat(interests.findAll()).isEmpty();
        want.ask("beto", null);
        interests.save(ana, clock.instant());
        review.approve("pastor", propose.propose("ana", details("Norte", 2), OWN_HOME).id(), 1);
        // Leading one, nobody had to accept them.
        assertThat(want.interested()).containsExactly(beto);
        erase.deleteOld();
        assertThat(interests.findAll()).containsExactly(beto);
        interests.delete(List.of(beto));
        interests.save(beto, clock.instant().minus(Duration.ofDays(366)));
        assertThat(erase.deleteOld()).isEqualTo(1);
        assertThat(interests.findAll()).isEmpty();
    }

    @Test
    void aProposalIsNotOfficialUntilThePastorApprovesIt() {
        final UUID id = propose.propose("ana", details("Norte", 2), OWN_HOME).id();
        assertThat(told(NoticeKind.GROUP_WAITING)).containsExactly(pastor);
        assertThat(join.board("beto").groups()).isEmpty();
        assertThat(join.mine("beto")).isEmpty();
        refused("NOT_FOUND", () -> join.ask("beto", id, null));
        refused("FORBIDDEN", () -> review.waiting("beto"));
        refused("FORBIDDEN", () -> review.approve("ana", id, 1));
        final ReviewGroupsUseCase.Waiting waiting = review.waiting("pastor").getFirst();
        assertThat(waiting.proposer().id()).isEqualTo(ana);
        assertThat(waiting.host().id()).isEqualTo(ana);
        assertThat(waiting.own()).isFalse();
        assertThat(waiting.neighbors()).isEmpty();
        refused("GROUP_CHANGED", () -> review.approve("pastor", id, 9));
        review.approve("pastor", id, 1);
        assertThat(told(NoticeKind.GROUP_CHANGED)).containsExactly(ana);
        assertThat(groups.kinds()).containsExactly(GroupEvent.Kind.APPROVED);
        final JoinGroupsUseCase.Card card = join.board("beto").groups().getFirst();
        assertThat(card.leaders()).extracting(Identity::id).containsExactly(ana);
        assertThat(card.spots()).isEqualTo(2);
        assertThat(card.leading()).isFalse();
        assertThat(join.board("ana").groups().getFirst().leading()).isTrue();
        refused("GROUP_CHANGED", () -> review.approve("pastor", id, 2));
        propose.propose("beto", details("Otro", 5), OWN_HOME);
        assertThat(review.waiting("pastor").getFirst().neighbors())
                .containsExactly(new ReviewGroupsUseCase.Neighbor("Norte", 2));
    }

    @Test
    void nobodyApprovesTheirOwnAndTheReasonReachesWhoProposed() {
        final UUID own = propose.propose("pastor", details("Mío", 2), OWN_HOME).id();
        assertThat(told(NoticeKind.GROUP_WAITING)).isEmpty();
        assertThat(review.waiting("pastor").getFirst().own()).isTrue();
        refused("OWN_GROUP", () -> review.approve("pastor", own, 1));
        final UUID id = propose.propose("ana", details("Norte", 2), OWN_HOME).id();
        review.giveBack("pastor", id, "Cambia la hora", 1);
        assertThat(mine("ana", id).group().note()).isEqualTo("Cambia la hora");
        refused("GROUP_CHANGED", () -> propose.edit("ana", id, details("Norte", 4), 1));
        propose.edit("ana", id, details("Norte", 4), 2);
        assertThat(told(NoticeKind.GROUP_WAITING)).containsExactly(pastor, pastor);
        review.reject("pastor", id, "Ya hay otro cerca", 3);
        refused("NOT_FOUND", () -> review.reject("pastor", UUID.randomUUID(), "Ya hay otro", 1));
        refused("NOT_FOUND", () -> review.approve("pastor", UUID.randomUUID(), 1));
        clock.pass(Duration.ofDays(91));
        assertThat(erase.deleteOld()).isOne();
        assertThat(groups.find(id)).isEmpty();
    }

    @Test
    void someoneElseHostsOnlyIfTheyAgree() {
        refused("PERSON_NOT_FOUND", () -> propose.propose("ana", details("Norte", 2), new Home("nadie", null)));
        refused("INVALID_GROUP", () -> propose.propose("ana", details("Norte", 2), new Home("ana", null)));
        church.apart.add(Set.of(ana, beto));
        refused("PERSON_NOT_FOUND", () -> propose.propose("ana", details("Norte", 2), new Home("beto", null)));
        church.apart.clear();
        church.minors.add(beto);
        refused("PERSON_NOT_FOUND", () -> propose.propose("ana", details("Norte", 2), new Home("beto", null)));
        church.minors.clear();
        final UUID id = propose.propose("ana", details("Norte", 2), new Home(" beto ", null)).id();
        assertThat(told(NoticeKind.GROUP_HOST_ASKED)).containsExactly(beto);
        assertThat(told(NoticeKind.GROUP_WAITING)).isEmpty();
        refused("NO_HOST", () -> review.approve("pastor", id, 1));
        refused("NOT_FOUND", () -> host.agree("carla", id, PLACE));
        host.agree("beto", id, PLACE);
        assertThat(told(NoticeKind.GROUP_WAITING)).containsExactly(pastor);
        assertThat(told(NoticeKind.GROUP_CHANGED)).containsExactly(ana);
        assertThat(mine("ana", id).place()).isNull();
        assertThat(mine("ana", id).host().id()).isEqualTo(beto);
        assertThat(mine("beto", id).place()).isEqualTo(PLACE);
        host.agree("beto", id, "Carrera falsa 9");
        assertThat(told(NoticeKind.GROUP_CHANGED)).hasSize(1);
        host.leave("beto", id);
        assertThat(groups.find(id).orElseThrow().place()).isNull();
        refused("NO_HOST", () -> review.approve("pastor", id, 4));
        assertThat(review.waiting("pastor").getFirst().host()).isNull();
        propose.edit("ana", id, details("Norte", 3), 4);
        propose.move("ana", id, new Home("carla", null), 5);
        assertThat(told(NoticeKind.GROUP_HOST_ASKED)).containsExactly(beto, carla);
        propose.move("ana", id, OWN_HOME, 6);
        church.outside.add(ana);
        refused("NO_HOST", () -> review.approve("pastor", id, 7));
        church.outside.clear();
        review.approve("pastor", id, 7);
        assertThat(mine("ana", id).place()).isEqualTo(PLACE);
        refused("INVALID_GROUP", () -> propose.move("ana", id, new Home("", null), 8));
    }

    @Test
    void thePlaceIsOnlyForThoseWhoAreInAndTheLastSpotIsGivenOnce() {
        final UUID id = official("ana", 2);
        final UUID dario = church.add("dario");
        for (final String each : List.of("beto", "carla", "dario")) {
            join.ask(each, id, "Hola");
        }
        assertThat(told(NoticeKind.GROUP_JOIN_ASKED)).containsExactly(ana, ana, ana);
        refused("ASK_LATER", () -> join.ask("beto", id, null));
        refused("INVALID_GROUP", () -> join.ask("ana", id, null));
        assertThat(mine("beto", id).place()).isNull();
        assertThat(mine("beto", id).host()).isNull();
        assertThat(mine("ana", id).waiting()).isEqualTo(3);
        assertThat(lead.people("ana", id)).hasSize(3);
        refused("NOT_FOUND", () -> lead.people("beto", id));
        refused("NOT_FOUND", () -> lead.answer("beto", id, beto, true));
        refused("NOT_FOUND", () -> lead.answer("ana", id, pastor, true));
        lead.answer("ana", id, beto, true);
        lead.answer("ana", id, carla, true);
        refused("GROUP_FULL", () -> lead.answer("ana", id, dario, true));
        refused("GROUP_CHANGED", () -> lead.answer("ana", id, carla, false));
        assertThat(mine("beto", id).place()).isEqualTo(PLACE);
        assertThat(join.board("beto").groups().getFirst().spots()).isZero();
        assertThat(join.board("beto").groups().getFirst().status()).isEqualTo(Membership.Status.IN);
        refused("GROUP_FULL", () -> join.ask("pastor", id, null));
        refused("INVALID_GROUP", () -> propose.edit("ana", id, details("Norte", 1), 2));
        lead.answer("ana", id, dario, false);
        assertThat(told(NoticeKind.GROUP_CHANGED)).contains(beto, carla, dario);

        join.leave("beto", id);
        assertThat(join.mine("beto")).isEmpty();
        join.leave("dario", id);
        refused("ASK_LATER", () -> join.ask("dario", id, null));
        lead.remove("ana", id, carla);
        assertThat(mine("carla", id).place()).isNull();
        refused("NOT_FOUND", () -> lead.remove("ana", id, carla));
        clock.pass(Duration.ofDays(31));
        join.ask("carla", id, null);
        assertThat(erase.deleteOld()).isOne();
        assertThat(groups.kinds()).contains(GroupEvent.Kind.MEMBER_ACCEPTED, GroupEvent.Kind.MEMBER_DECLINED,
                GroupEvent.Kind.MEMBER_REMOVED);
    }

    @Test
    void theWhatsAppGroupIsOnlyForThoseWhoAreIn() {
        final UUID id = official("ana", 3);
        final String link = "https://chat.whatsapp.com/ABCDEF123456";
        refused("NOT_FOUND", () -> lead.chatAt("beto", id, link));
        refused("INVALID_GROUP", () -> lead.chatAt("ana", id, "https://otra.test/ABCDEF123456"));
        lead.chatAt("ana", id, link + "?mode=ems");
        assertThat(mine("ana", id).chat()).isEqualTo(link);
        join.ask("beto", id, null);
        assertThat(mine("beto", id).chat()).isNull();
        lead.answer("ana", id, beto, true);
        assertThat(mine("beto", id).chat()).isEqualTo(link);
        groups.busy = true;
        refused("GROUP_CHANGED", () -> lead.chatAt("ana", id, link));
        groups.busy = false;
        lead.chatAt("ana", id, " ");
        assertThat(mine("beto", id).chat()).isNull();
        final UUID proposal = propose.propose("ana", details("Sur", 2), OWN_HOME).id();
        assertThatThrownBy(() -> groups.find(proposal).orElseThrow().chatAt(link, clock.instant()))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void moreSpotsThanPeopleAreNeeded() {
        final UUID id = official("ana", 3);
        for (final String each : List.of("beto", "carla", "pastor")) {
            join.ask(each, id, null);
        }
        lead.answer("ana", id, beto, true);
        lead.answer("ana", id, carla, true);
        lead.answer("ana", id, pastor, true);
        refused("INVALID_GROUP", () -> propose.edit("ana", id, details("Norte", 2), 2));
        propose.edit("ana", id, details("Norte", 5), 2);
        assertThat(join.board("beto").groups().getFirst().spots()).isEqualTo(2);
    }

    @Test
    void aBlockHidesTheGroupAndTheHome() {
        final UUID id = propose.propose("ana", details("Norte", 4), new Home("carla", null)).id();
        host.agree("carla", id, PLACE);
        review.approve("pastor", id, 2);
        refused("INVALID_GROUP", () -> join.ask("carla", id, null));
        join.ask("beto", id, null);
        church.apart.add(Set.of(beto, carla));
        refused("NOT_READY", () -> lead.answer("ana", id, beto, true));
        church.apart.clear();
        church.outside.add(beto);
        refused("NOT_READY", () -> lead.answer("ana", id, beto, true));
        church.outside.clear();
        lead.answer("ana", id, beto, true);
        assertThat(mine("beto", id).place()).isEqualTo(PLACE);
        church.apart.add(Set.of(beto, carla));
        assertThat(mine("beto", id).place()).isNull();
        assertThat(mine("beto", id).host()).isNull();
        assertThat(join.board("beto").groups()).isEmpty();
        church.apart.clear();
        church.apart.add(Set.of(ana, pastor));
        assertThat(join.board("pastor").groups()).isEmpty();
        refused("NOT_FOUND", () -> join.ask("pastor", id, null));
        // Whoever hosts an official one tells its leaders when they stop.
        final int before = told(NoticeKind.GROUP_CHANGED).size();
        propose.edit("ana", id, details("Norte", 5), 3);
        host.leave("carla", id);
        assertThat(told(NoticeKind.GROUP_CHANGED).subList(before, before + 2)).containsExactly(carla, ana);
        assertThat(mine("beto", id).place()).isNull();
        host.leave("ana", propose.propose("ana", details("Sur", 4), OWN_HOME).id());
    }

    @Test
    void someoneMayKeepThreeProposalsAndWithdrawThem() {
        UUID id = null;
        for (int number = 0; number < 3; number++) {
            id = propose.propose("ana", details("Norte " + number, 2), OWN_HOME).id();
        }
        final UUID last = id;
        refused("TOO_MANY_GROUPS", () -> propose.propose("ana", details("Norte", 2), OWN_HOME));
        refused("NOT_FOUND", () -> propose.withdraw("beto", last));
        refused("NOT_FOUND", () -> propose.edit("beto", last, details("Norte", 2), 1));
        propose.withdraw("ana", last);
        propose.propose("ana", details("Norte", 2), OWN_HOME);
        final UUID official = official("beto", 2);
        refused("NOT_FOUND", () -> propose.withdraw("beto", official));
        groups.busy = true;
        refused("GROUP_CHANGED", () -> propose.edit("beto", official, details("Norte", 2), 2));
        refused("GROUP_CHANGED", () -> host.leave("beto", official));
        final UUID other = groups.findProposed().getFirst().id();
        refused("GROUP_CHANGED", () -> review.reject("pastor", other, "Ya hay otro", 1));
        groups.busy = false;
        church.silent.add(ana);
        refused("GROUP_CHANGED", () -> review.approve("pastor", other, 1));
    }

    @Test
    void forgettingAPersonTakesTheirHomeAndTheirPlaceInEachGroup() {
        final UUID official = official("ana", 4);
        final UUID proposal = propose.propose("ana", details("Sur", 2), OWN_HOME).id();
        final UUID hosted = propose.propose("beto", details("Este", 2), new Home("ana", null)).id();
        host.agree("ana", hosted, PLACE);
        join.ask("beto", official, "Hola");
        erase.erase(ana);
        assertThat(groups.find(proposal)).isEmpty();
        assertThat(groups.find(hosted).orElseThrow().place()).isNull();
        assertThat(groups.find(official).orElseThrow().place()).isNull();
        assertThat(groups.find(official).orElseThrow().proposedBy()).isNull();
        erase.erase(beto);
        assertThat(members.all).isEmpty();
        assertThat(groups.find(hosted)).isEmpty();
        // Its new leader does not depend on who proposed it.
        assertThat(join.mine("ana")).hasSize(1);
        church.led.clear();
        assertThat(join.mine("ana")).isEmpty();
        assertThat(join.board("beto").groups()).isEmpty();
        assertThat(erase.deleteOld()).isOne();
        assertThat(groups.all).isEmpty();
    }

    @Test
    void oneThatTheChurchClosedIsNotShownToThoseWhoWereIn() {
        final UUID id = official("ana", 2);
        join.ask("beto", id, null);
        lead.answer("ana", id, beto, true);
        church.led.clear();
        assertThat(join.mine("beto")).isEmpty();
        assertThat(join.mine("ana")).isEmpty();
        refused("NOT_FOUND", () -> join.ask("carla", id, null));
        host.leave("ana", id);
        assertThat(new Home("x", PLACE).toString()).doesNotContain("falsa");
        assertThat(groups.find(id).orElseThrow().place()).isNull();
    }

    @Test
    void eachOneSaysWhetherTheyGoAndOnlyTheLeaderReadsTheNames() {
        final UUID id = withBeto();
        final LocalDate thursday = LocalDate.of(2026, 12, 31);
        assertThat(organize.agenda("beto", id)).satisfies(each -> {
            assertThat(each.leading()).isFalse();
            assertThat(each.member()).isTrue();
            assertThat(each.meetings()).hasSize(4);
            assertThat(each.meetings().getFirst().time()).isEqualTo(LocalTime.of(19, 30));
            assertThat(each.meetings().getFirst().going()).isNull();
        });
        refused("NOT_FOUND", () -> organize.agenda("carla", id));
        refused("NOT_FOUND", () -> organize.agenda("ana", UUID.randomUUID()));
        organize.answer("beto", id, thursday, true);
        assertThat(organize.agenda("beto", id).meetings().getFirst()).satisfies(each -> {
            assertThat(each.going()).isTrue();
            assertThat(each.replies()).isNull();
        });
        assertThat(organize.agenda("ana", id).meetings().getFirst().replies().going()).containsExactly("beto");
        organize.answer("beto", id, thursday, false);
        assertThat(organize.agenda("ana", id).meetings().getFirst().replies().notGoing()).containsExactly("beto");
        church.bySubject.put("beto", new Identity(beto, null, "beto"));
        assertThat(organize.agenda("ana", id).meetings().getFirst().replies().notGoing())
                .containsExactly("Sin nombre");
        organize.answer("beto", id, thursday, null);
        assertThat(meetings.answers).isEmpty();
        refused("NOT_FOUND", () -> organize.answer("carla", id, thursday, true));
        refused("NOT_FOUND", () -> organize.answer("ana", id, thursday, true));
        refused("NO_MEETING", () -> organize.answer("beto", id, thursday.plusDays(1), true));
        organize.answer("beto", id, thursday, true);
        clock.pass(Duration.ofDays(6));
        assertThat(erase.deleteOld()).isOne();
    }

    @Test
    void theLeaderCancelsMovesAndAddsMeetings() {
        final UUID id = withBeto();
        final LocalDate thursday = LocalDate.of(2026, 12, 31);
        organize.answer("beto", id, thursday, true);
        final int before = told(NoticeKind.GROUP_CHANGED).size();
        refused("NOT_FOUND", () -> organize.change("beto", id, thursday, meeting(null, true)));
        organize.change("ana", id, thursday, new Meeting.Change(null, "Salmo 23", false));
        assertThat(told(NoticeKind.GROUP_CHANGED)).hasSize(before);
        organize.change("ana", id, thursday, meeting(null, true));
        assertThat(told(NoticeKind.GROUP_CHANGED).subList(before, before + 1)).containsExactly(beto);
        assertThat(meetings.answers).isEmpty();
        refused("NO_MEETING", () -> organize.answer("beto", id, thursday, true));
        organize.change("ana", id, thursday, meeting(LocalTime.of(18, 0), false));
        assertThat(organize.agenda("beto", id).meetings().getFirst().time()).isEqualTo(LocalTime.of(18, 0));
        organize.change("ana", id, thursday, meeting(null, false));
        refused("NO_MEETING", () -> organize.change("ana", id, thursday.minusDays(1), meeting(null, true)));
        organize.change("ana", id, thursday.minusDays(1), meeting(null, false));
        assertThat(told(NoticeKind.GROUP_CHANGED)).hasSize(before + 4);
        organize.answer("beto", id, thursday.minusDays(1), true);
        propose.edit("ana", id, new Group.Details("Norte", "Leemos la Biblia y oramos", "Centro", DayOfWeek.FRIDAY,
                LocalTime.of(19, 30), 4), 2);
        assertThat(told(NoticeKind.GROUP_CHANGED)).hasSize(before + 5);
        propose.move("ana", id, new Home(null, "Carrera falsa 9"), 3);
        assertThat(told(NoticeKind.GROUP_CHANGED)).hasSize(before + 6);
    }

    @Test
    void aPausedGroupIsNotFoundAndItsHomeIsNotShown() {
        final UUID id = withBeto();
        join.ask("carla", id, null);
        refused("FORBIDDEN", () -> supervise.official("ana"));
        assertThat(supervise.official("pastor")).singleElement().satisfies(each -> {
            assertThat(each.people()).isOne();
            assertThat(each.leaders()).containsExactly("ana");
            assertThat(each.own()).isFalse();
            assertThat(each.toString()).doesNotContain("falsa");
        });
        refused("GROUP_CHANGED", () -> supervise.pause("pastor", id, "Falta alguien", 9));
        supervise.pause("pastor", id, "Falta alguien", 2);
        assertThat(told(NoticeKind.GROUP_CHANGED)).contains(ana, beto);
        assertThat(join.board("beto").groups()).isEmpty();
        assertThat(mine("beto", id).place()).isNull();
        assertThat(mine("ana", id).place()).isEqualTo(PLACE);
        assertThat(mates.groupsOf(beto)).isEmpty();
        assertThat(mates.peopleOf(id)).isEmpty();
        refused("NOT_FOUND", () -> organize.agenda("beto", id));
        refused("GROUP_PAUSED", () -> organize.answer("beto", id, LocalDate.of(2026, 12, 31), true));
        refused("GROUP_PAUSED", () -> lead.answer("ana", id, carla, true));
        final int before = told(NoticeKind.GROUP_CHANGED).size();
        propose.move("ana", id, new Home(null, "Carrera falsa 9"), 3);
        assertThat(told(NoticeKind.GROUP_CHANGED)).hasSize(before);
        church.led.put(id, pastor);
        refused("OWN_GROUP", () -> supervise.resume("pastor", id, 4));
        church.led.put(id, ana);
        supervise.resume("pastor", id, 4);
        assertThat(mine("beto", id).place()).isEqualTo("Carrera falsa 9");
        assertThat(groups.kinds()).contains(GroupEvent.Kind.PAUSED, GroupEvent.Kind.RESUMED);
        refused("NOT_FOUND", () -> supervise.pause("pastor", UUID.randomUUID(), "Falta alguien", 1));
    }

    @Test
    void anotherPersonLeadsAndTheFirstOneStopsAtOnce() {
        final UUID id = propose.propose("ana", details("Norte", 4), new Home("carla", null)).id();
        host.agree("carla", id, PLACE);
        review.approve("pastor", id, 2);
        join.ask("beto", id, null);
        lead.answer("ana", id, beto, true);
        assertThat(mates.peopleOf(id)).containsExactlyInAnyOrder(ana, beto, carla);
        assertThat(mates.groupsOf(carla)).containsEntry(id, "Norte");
        refused("FORBIDDEN", () -> supervise.changeLeader("ana", id, "beto"));
        refused("OWN_GROUP", () -> supervise.changeLeader("pastor", id, "pastor"));
        refused("PERSON_NOT_FOUND", () -> supervise.changeLeader("pastor", id, "nadie"));
        refused("INVALID_GROUP", () -> supervise.changeLeader("pastor", id, "ana"));
        church.minors.add(beto);
        refused("PERSON_NOT_FOUND", () -> supervise.changeLeader("pastor", id, "beto"));
        church.minors.clear();
        church.apart.add(Set.of(beto, carla));
        refused("PERSON_NOT_FOUND", () -> supervise.changeLeader("pastor", id, "beto"));
        church.apart.clear();
        supervise.changeLeader("pastor", id, " beto ");
        assertThat(mates.peopleOf(id)).containsExactlyInAnyOrder(beto, carla);
        assertThat(mates.groupsOf(ana)).isEmpty();
        assertThat(members.all).isEmpty();
        assertThat(mine("ana", id).place()).isNull();
        assertThat(mine("beto", id).leading()).isTrue();
        assertThat(told(NoticeKind.GROUP_CHANGED)).contains(ana, beto, carla);
        assertThat(groups.kinds()).contains(GroupEvent.Kind.LEADER_CHANGED);
        host.leave("carla", id);
        assertThat(mates.peopleOf(id)).containsExactly(beto);
        supervise.changeLeader("pastor", id, "ana");
        church.led.clear();
        assertThat(mates.peopleOf(id)).isEmpty();
        assertThat(supervise.official("pastor")).isEmpty();
        refused("NOT_FOUND", () -> supervise.changeLeader("pastor", id, "beto"));
    }

    private UUID withBeto() {
        final UUID id = official("ana", 4);
        join.ask("beto", id, null);
        lead.answer("ana", id, beto, true);
        return id;
    }

    private static Meeting.Change meeting(LocalTime time, boolean cancelled) {
        return new Meeting.Change(time, null, cancelled);
    }

    private UUID official(String leader, int capacity) {
        final UUID id = propose.propose(leader, details("Norte", capacity), OWN_HOME).id();
        review.approve("pastor", id, 1);
        return id;
    }

    private JoinGroupsUseCase.Own mine(String subject, UUID id) {
        final JoinGroupsUseCase.Own own = join.mine(subject).stream().filter(each -> each.group().id().equals(id))
                .findFirst().orElseThrow();
        assertThat(own.toString()).doesNotContain("falsa");
        return own;
    }

    private List<UUID> told(NoticeKind kind) {
        return notices.all().stream().filter(each -> each.kind() == kind).map(SentNotices.Sent::accountId).toList();
    }

    private static Group.Details details(String name, int capacity) {
        return new Group.Details(name, "Leemos la Biblia y oramos", "Centro", DayOfWeek.THURSDAY,
                LocalTime.of(19, 30), capacity);
    }

    private static void refused(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                failure -> assertThat(failure.getCode()).isEqualTo(code));
    }

    private static final class Moment extends Clock {
        private Instant now;

        Moment(Instant now) {
            this.now = now;
        }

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

    /** Everything that the other modules answer. */
    private static final class Church implements People, Protection, Quotas, Consents, Safeguards, MinorRecords,
            GroupLeaders, Pastors {
        private final Map<String, Identity> bySubject = new LinkedHashMap<>();
        private final Set<UUID> outside = new HashSet<>();
        private final Set<UUID> silent = new HashSet<>();
        private final Set<UUID> minors = new HashSet<>();
        private final Set<Set<UUID>> apart = new HashSet<>();
        private final Set<UUID> approvers = new HashSet<>();
        /** They read as a pastor does, without being one. */
        private final Set<UUID> watchers = new HashSet<>();
        private final Map<UUID, UUID> led = new HashMap<>();
        private final Map<UUID, String> names = new HashMap<>();

        UUID add(String subject) {
            final UUID id = UUID.randomUUID();
            bySubject.put(subject, new Identity(id, subject, subject));
            return id;
        }

        @Override
        public Identity caller(String subject) {
            return bySubject.get(subject);
        }

        @Override
        public List<Identity> findAll(Collection<UUID> ids) {
            return bySubject.values().stream().filter(each -> ids.contains(each.id())).toList();
        }

        @Override
        public boolean isInCommunity(UUID id) {
            return !outside.contains(id);
        }

        @Override
        public Optional<Identity> findByCode(String code) {
            return Optional.ofNullable(bySubject.get(code));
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
            assertThat(bySubject).containsKey(subject);
        }

        @Override
        public Set<Purpose> given(UUID accountId) {
            return silent.contains(accountId) ? Set.of() : Set.of(Purpose.PERSONAL_DATA);
        }

        @Override
        public Set<Purpose> givenUntilCommit(UUID accountId) {
            return given(accountId);
        }

        @Override
        public boolean areApart(UUID one, UUID other) {
            return apart.contains(Set.of(one, other));
        }

        @Override
        public boolean isAdult(UUID accountId) {
            return !minors.contains(accountId);
        }

        @Override
        public Pastor pastor(String subject) {
            final UUID id = caller(subject).id();
            return watchers.contains(id) ? new Pastor(id, false) : new Pastor(approver(subject).id(), true);
        }

        @Override
        public List<Pastor> all() {
            return Stream.concat(approvers.stream().map(id -> new Pastor(id, true)),
                    watchers.stream().map(id -> new Pastor(id, false))).toList();
        }

        @Override
        public Identity approver(String subject) {
            final Identity caller = caller(subject);
            if (!approvers.contains(caller.id())) {
                throw new DomainException("FORBIDDEN", ErrorKind.FORBIDDEN, "No") {
                };
            }
            return caller;
        }

        @Override
        public List<UUID> approvers() {
            return List.copyOf(approvers);
        }

        @Override
        public void open(UUID groupId, String name, UUID leaderId, UUID approvedBy) {
            led.put(groupId, leaderId);
            names.put(groupId, name);
        }

        @Override
        public void replace(UUID groupId, UUID leaderId, UUID changedBy) {
            led.put(groupId, leaderId);
        }

        @Override
        public Map<UUID, Led> find(Collection<UUID> groupIds) {
            return groupIds.stream().filter(led::containsKey).collect(Collectors.toMap(id -> id,
                    id -> new Led(names.get(id), findAll(List.of(led.get(id))))));
        }

        @Override
        public List<UUID> ledBy(UUID accountId) {
            return led.entrySet().stream().filter(each -> each.getValue().equals(accountId)).map(Map.Entry::getKey)
                    .toList();
        }

        @Override
        public Identity recordKeeper(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Identity reporter(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Protector protector(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Protector> protectors() {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isSuspended(UUID accountId) {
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
            throw new UnsupportedOperationException();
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
        public void askPrayer(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int policyVersion() {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isProfileHidden(UUID accountId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<MinorRecord> find(UUID recordId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<MinorRecord> similar(String legalName, LocalDate birthDate, UUID readBy) {
            throw new UnsupportedOperationException();
        }

        @Override
        public UUID register(String legalName, LocalDate birthDate, String support, UUID keeper, boolean anyway) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class Groups implements GroupRepository {
        private final Map<UUID, Group> all = new LinkedHashMap<>();
        private final List<GroupEvent> events = new ArrayList<>();
        private boolean busy;

        List<GroupEvent.Kind> kinds() {
            return events.stream().map(GroupEvent::kind).toList();
        }

        @Override
        public Optional<Group> find(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public Optional<Group> findForChange(UUID id) {
            return find(id);
        }

        @Override
        public List<Group> findAll(Collection<UUID> ids) {
            return all.values().stream().filter(each -> ids.contains(each.id())).toList();
        }

        @Override
        public List<Group> findOfficial() {
            return all.values().stream().filter(Group::isOfficial).toList();
        }

        @Override
        public List<Group> findProposed() {
            return all.values().stream().filter(each -> each.status() == GroupStatus.PROPOSED).toList();
        }

        @Override
        public List<Group> findByAccount(UUID accountId) {
            return all.values().stream()
                    .filter(each -> accountId.equals(each.proposedBy()) || each.isHostedBy(accountId)).toList();
        }

        @Override
        public void add(Group group) {
            all.put(group.id(), group);
        }

        @Override
        public boolean update(Group group) {
            final boolean fresh = !busy && all.get(group.id()).version() == group.version() - 1;
            if (fresh) {
                all.put(group.id(), group);
            }
            return fresh;
        }

        @Override
        public void delete(UUID id) {
            all.remove(id);
        }

        @Override
        public int deleteRejectedBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> each.status() == GroupStatus.REJECTED && each.changedAt().isBefore(when));
            return before - all.size();
        }

        @Override
        public void log(GroupEvent event) {
            events.add(event);
        }
    }

    private static final class Meetings implements MeetingRepository {
        private final Map<LocalDate, Meeting> changed = new HashMap<>();
        private final Map<List<Object>, Attendance> answers = new HashMap<>();

        @Override
        public List<Meeting> findFrom(UUID groupId, LocalDate day) {
            return List.copyOf(changed.values());
        }

        @Override
        public void save(Meeting meeting) {
            changed.put(meeting.day(), meeting);
        }

        @Override
        public List<Attendance> findAnswers(UUID groupId, LocalDate from) {
            return List.copyOf(answers.values());
        }

        @Override
        public void saveAnswer(Attendance answer) {
            answers.put(List.of(answer.accountId(), answer.day()), answer);
        }

        @Override
        public void deleteAnswer(UUID groupId, UUID accountId, LocalDate day) {
            answers.remove(List.of(accountId, day));
        }

        @Override
        public void deleteAnswers(UUID groupId, LocalDate day) {
            answers.values().removeIf(each -> each.day().equals(day));
        }

        @Override
        public int deleteBefore(LocalDate day) {
            final int before = answers.size();
            answers.values().removeIf(each -> each.day().isBefore(day));
            return before - answers.size();
        }
    }

    private static final class Homes implements HomeOfferRepository {
        private final Map<UUID, HomeOffer> all = new LinkedHashMap<>();
        private final List<HomeOfferEvent.Kind> done = new ArrayList<>();

        @Override
        public Optional<HomeOffer> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).findFirst();
        }

        @Override
        public Optional<HomeOffer> findForChange(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<HomeOffer> findAll() {
            return List.copyOf(all.values());
        }

        @Override
        public void add(HomeOffer offer) {
            all.put(offer.id(), offer);
        }

        @Override
        public boolean update(HomeOffer offer) {
            return all.get(offer.id()).version() == offer.version() - 1 && all.put(offer.id(), offer) != null;
        }

        @Override
        public void deleteByAccount(UUID accountId) {
            all.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteEndedBefore(LocalDate day) {
            final int before = all.size();
            all.values().removeIf(each -> each.terms().lastDay() != null && each.terms().lastDay().isBefore(day));
            return before - all.size();
        }

        @Override
        public void log(HomeOfferEvent event) {
            done.add(event.kind());
        }
    }

    private static final class Interests implements InterestRepository {
        private final Map<UUID, Wish> all = new HashMap<>();
        private final Map<UUID, Instant> toldAt = new HashMap<>();

        @Override
        public Optional<Wish> find(UUID accountId) {
            return Optional.ofNullable(all.get(accountId));
        }

        @Override
        public Set<UUID> findAll() {
            return Set.copyOf(all.keySet());
        }

        @Override
        public void save(UUID accountId, Instant when) {
            all.putIfAbsent(accountId, new Wish(when, false, false));
        }

        @Override
        public void need(UUID accountId, boolean near, boolean stepFree) {
            all.computeIfPresent(accountId, (id, wish) -> new Wish(wish.since(), near, stepFree));
        }

        @Override
        public Map<UUID, Wish> findAll(Collection<UUID> accountIds) {
            return all.entrySet().stream().filter(each -> accountIds.contains(each.getKey()))
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }

        @Override
        public Set<UUID> takeUntold(Collection<UUID> accountIds, Instant before, Instant now) {
            final Set<UUID> untold = accountIds.stream().filter(all::containsKey)
                    .filter(each -> !toldAt.containsKey(each) || toldAt.get(each).isBefore(before))
                    .collect(Collectors.toSet());
            untold.forEach(each -> toldAt.put(each, now));
            return untold;
        }

        @Override
        public void delete(Collection<UUID> accountIds) {
            accountIds.forEach(all::remove);
        }

        @Override
        public int deleteBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> each.since().isBefore(when));
            return before - all.size();
        }
    }

    private static final class Members implements MembershipRepository {
        private final Map<List<UUID>, Membership> all = new LinkedHashMap<>();

        @Override
        public Optional<Membership> find(UUID groupId, UUID accountId) {
            return Optional.ofNullable(all.get(List.of(groupId, accountId)));
        }

        @Override
        public List<Membership> findByGroup(UUID groupId) {
            return all.values().stream().filter(each -> each.groupId().equals(groupId))
                    .filter(each -> each.status() != Membership.Status.DECLINED).toList();
        }

        @Override
        public List<Membership> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public Map<UUID, Integer> count(Collection<UUID> groupIds) {
            return all.values().stream().filter(Membership::isIn).filter(each -> groupIds.contains(each.groupId()))
                    .collect(Collectors.toMap(Membership::groupId, each -> 1, Integer::sum));
        }

        @Override
        public void save(Membership membership) {
            all.put(List.of(membership.groupId(), membership.accountId()), membership);
        }

        @Override
        public void delete(UUID groupId, UUID accountId) {
            all.remove(List.of(groupId, accountId));
        }

        @Override
        public void deleteAll(UUID accountId) {
            all.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteDeclinedBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> each.status() == Membership.Status.DECLINED
                    && each.changedAt().isBefore(when));
            return before - all.size();
        }
    }
}
