package com.koinonia.nearby.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Supervision;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.nearby.model.Closeness;
import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.NearbyException;
import com.koinonia.nearby.model.Place;
import com.koinonia.nearby.model.gateways.HomePointRepository;
import com.koinonia.nearby.usecase.FindNeighboursUseCase.Need;
import com.koinonia.people.CommunityMember;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NearbyUseCasesTest {
    private static final double LATITUDE = 3.3712;
    private static final double LONGITUDE = -76.5304;
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };

    private final Church church = new Church();
    private final Homes homes = new Homes();
    private final FindNeighboursUseCase find = new FindNeighboursUseCase(church, church, church, church, church,
            homes, DIRECT, new Random(3), Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC));
    private UUID ana;
    private UUID luis;

    @BeforeEach
    void twoNeighbours() {
        ana = church.add("ana");
        luis = church.add("luis");
        find.mark("ana", LATITUDE, LONGITUDE);
        find.mark("luis", LATITUDE + 0.0072, LONGITUDE);
    }

    @Test
    void theHomeIsGivenOnlyToCountAndNeverWritten() {
        final HomePlaces.Point point = new LocateHomesUseCase(homes).of(List.of(luis)).get(luis);
        assertThat(point.latitude()).isEqualTo(homes.all.get(luis).home().latitude());
        assertThat(point).hasToString("Point[hidden]");
    }

    @Test
    void someoneAt800MetersIsWithinOneKilometerAndNotWithinHalf() {
        final FindNeighboursUseCase.Search search = find.search("ana", Closeness.ONE_KM);
        assertThat(search.more()).isFalse();
        assertThat(search.found()).singleElement().satisfies(found -> {
            assertThat(found.member().displayName()).isEqualTo("luis");
            assertThat(found.closeness()).isEqualTo(Closeness.ONE_KM);
            assertThat(found.point()).isEqualTo(homes.all.get(luis).shown()).isNotEqualTo(homes.all.get(luis).home());
        });
        assertThat(find.search("ana", Closeness.HALF_KM).found()).isEmpty();
        assertThat(church.searches).isEqualTo(2);
    }

    @Test
    void nobodyAppearsWithoutWantingToOrToWhomTheyBlocked() {
        church.withdraw(luis, Purpose.COMMUNITY_NEARBY);
        assertUnseen();
        church.given.get(luis).add(Purpose.COMMUNITY_NEARBY);
        church.hidden.add(luis);
        assertUnseen();
        church.hidden.clear();
        church.apart = true;
        assertUnseen();
        church.apart = false;
        assertThat(find.search("ana", Closeness.FIVE_KM).found()).hasSize(1);
    }

    @Test
    void whoDoesNotAppearDoesNotSearch() {
        assertThat(find.own("ana").need()).isNull();
        church.hidden.add(ana);
        needs(Need.PROFILE);
        church.withdraw(ana, Purpose.COMMUNITY_NEARBY);
        needs(Need.APPEAR);
        find.forget("ana");
        needs(Need.HOME);
        church.withdraw(ana, Purpose.PERSONAL_DATA);
        needs(Need.CONSENT);
        church.outside.add(ana);
        needs(Need.VERIFICATION);
        assertThat(church.searches).isZero();
    }

    @Test
    void thoseOfTheSameBuildingAppearInTheSamePoint() {
        final UUID eva = church.add("eva");
        find.mark("eva", LATITUDE + 0.00725, LONGITUDE);
        assertThat(homes.all.get(eva).shown()).isEqualTo(homes.all.get(luis).shown());
        assertThat(homes.all.get(eva).home()).isNotEqualTo(homes.all.get(luis).home());
    }

    @Test
    void theHomeIsKeptOnlyWithConsentAndErasedWithIt() {
        church.withdraw(ana, Purpose.PERSONAL_DATA);
        assertThatThrownBy(() -> find.mark("ana", LATITUDE, LONGITUDE)).isInstanceOf(NearbyException.class);
        new EraseHomeUseCase(homes).erase(ana);
        assertThat(find.own("ana").home()).isEmpty();
        assertThat(homes.all).containsOnlyKeys(luis);
    }

    @Test
    void whoRunsThePlatformSeesOnlyThePointsOfWhoAppears() {
        final WatchNeighboursUseCase watch = new WatchNeighboursUseCase(new Supervision() {
            @Override
            public List<UUID> churchAdmins() {
                return List.of();
            }

            @Override
            public void check(String subject) {
                if (!isSupervisor(subject)) {
                    throw NearbyException.notReady("No");
                }
            }

            @Override
            public boolean isSupervisor(String subject) {
                return "boss".equals(subject);
            }

            @Override
            public List<UUID> supervisors() {
                return List.of();
            }
        }, church, church, homes);
        assertThat(watch.everyone("boss").people()).extracting(WatchNeighboursUseCase.Shown::point)
                .containsExactlyInAnyOrder(homes.all.get(ana).shown(), homes.all.get(luis).shown());
        church.withdraw(ana, Purpose.COMMUNITY_NEARBY);
        assertThat(watch.everyone("boss").people()).singleElement()
                .satisfies(each -> assertThat(each.member().id()).isEqualTo(luis));
        assertThat(watch.points()).singleElement().satisfies(each -> assertThat(each.latitude())
                .isEqualTo(homes.all.get(luis).shown().latitude()));
        church.hidden.add(luis);
        assertThat(watch.everyone("boss").people()).isEmpty();
        assertThat(watch.points()).isEmpty();
        assertThat(watch.everyone("boss").more()).isFalse();
        assertThatThrownBy(() -> watch.everyone("ana")).isInstanceOf(NearbyException.class);
    }

    @Test
    void saysWhenThereAreMore() {
        for (int each = 0; each < FindNeighboursUseCase.MAX_FOUND; each++) {
            church.add("p" + each);
            find.mark("p" + each, LATITUDE, LONGITUDE + 0.0002);
        }
        final FindNeighboursUseCase.Search search = find.search("ana", Closeness.ONE_KM);
        assertThat(search.more()).isTrue();
        // The nearest ones stay.
        assertThat(search.found()).hasSize(FindNeighboursUseCase.MAX_FOUND)
                .noneMatch(found -> found.member().id().equals(luis));
    }

    private void needs(Need need) {
        assertThat(find.own("ana").need()).isEqualTo(need);
        assertThatThrownBy(() -> find.search("ana", Closeness.ONE_KM)).isInstanceOf(NearbyException.class);
    }

    private void assertUnseen() {
        assertThat(find.search("ana", Closeness.FIVE_KM).found()).isEmpty();
    }

    /** Everything that the other modules answer. */
    private static final class Church implements People, Quotas, CommunityProfiles, Consents, Safeguards {
        private final Map<String, Identity> bySubject = new HashMap<>();
        private final Map<UUID, Set<Purpose>> given = new HashMap<>();
        private final Set<UUID> hidden = new HashSet<>();
        private final Set<UUID> outside = new HashSet<>();
        private boolean apart;
        private int searches;

        UUID add(String subject) {
            final UUID id = UUID.randomUUID();
            bySubject.put(subject, new Identity(id, subject, subject));
            given.put(id, EnumSet.allOf(Purpose.class));
            return id;
        }

        void withdraw(UUID id, Purpose purpose) {
            given.get(id).remove(purpose);
        }

        @Override
        public Identity caller(String subject) {
            return bySubject.get(subject);
        }

        @Override
        public Identity recordKeeper(String subject) {
            throw new UnsupportedOperationException();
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
        public void searchNearby(String subject) {
            searches++;
        }

        @Override
        public void moveHome(String subject) {
            assertThat(bySubject).containsKey(subject);
        }

        @Override
        public void exportRecords(String subject) {
            throw new UnsupportedOperationException();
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
            throw new UnsupportedOperationException();
        }

        @Override
        public void askPrayer(String subject) {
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
        public Optional<CommunityMember> visible(UUID id) {
            return hidden.contains(id) ? Optional.empty() : findAll(List.of(id)).stream().findFirst()
                    .map(each -> new CommunityMember(id, each.displayName(), null));
        }

        @Override
        public Optional<String> phone(UUID id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Set<Purpose> given(UUID id) {
            return given.get(id);
        }

        @Override
        public Set<Purpose> givenUntilCommit(UUID id) {
            return given(id);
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
        public boolean isProfileHidden(UUID id) {
            return false;
        }
    }

    private static final class Homes implements HomePointRepository {
        private final Map<UUID, HomePoint> all = new HashMap<>();

        @Override
        public Optional<HomePoint> find(UUID accountId) {
            return Optional.ofNullable(all.get(accountId));
        }

        @Override
        public List<HomePoint> findAll(Collection<UUID> accountIds) {
            return all.values().stream().filter(each -> accountIds.contains(each.accountId())).toList();
        }

        @Override
        public List<HomePoint> findAll(int limit) {
            return all.values().stream().limit(limit).toList();
        }

        @Override
        public List<HomePoint> findLivingIn(Place.Area area) {
            return all.values().stream().filter(each -> isIn(each.home(), area)).toList();
        }

        @Override
        public List<HomePoint> findShownIn(Place.Area area) {
            return all.values().stream().filter(each -> isIn(each.shown(), area)).toList();
        }

        @Override
        public void save(HomePoint point) {
            all.put(point.accountId(), point);
        }

        @Override
        public void delete(UUID accountId) {
            all.remove(accountId);
        }

        private static boolean isIn(Place place, Place.Area area) {
            return place.latitude() >= area.south() && place.latitude() <= area.north()
                    && place.longitude() >= area.west() && place.longitude() <= area.east();
        }
    }
}
