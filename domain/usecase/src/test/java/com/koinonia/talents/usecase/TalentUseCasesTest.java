package com.koinonia.talents.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.CommunityMember;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.talents.model.Connection;
import com.koinonia.talents.model.ConnectionStatus;
import com.koinonia.talents.model.ReviewStatus;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentCategory;
import com.koinonia.talents.model.TalentKind;
import com.koinonia.talents.model.TalentReview;
import com.koinonia.talents.model.TalentSearch;
import com.koinonia.talents.model.Terms;
import com.koinonia.talents.model.gateways.ConnectionRepository;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class TalentUseCasesTest {
    private static final TalentSearch ANY = new TalentSearch(null, null, null, null, null);
    private static final String MESSAGE = "¿Me ayudas con una gotera?";

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);
    private final Church church = new Church();
    private final Talents talents = new Talents();
    private final Connections connections = new Connections();
    private final SentNotices notices = new SentNotices();
    private final FindTalentsUseCase find =
            new FindTalentsUseCase(church, church, church, church, church, talents);
    private final ManageTalentsUseCase manage =
            new ManageTalentsUseCase(church, church, talents, find, new Direct());
    private final ReviewTalentsUseCase review = new ReviewTalentsUseCase(church, talents, new Direct(), clock);
    private final ConnectPeopleUseCase connect =
            new ConnectPeopleUseCase(church, church, church, church, find, talents, connections,
                    notices, new Direct(), clock);
    private final UUID ana = church.add("ana", "Laureles");
    private final UUID luis = church.add("luis", null);

    @Test
    void aTalentIsDescribedOnlyAsOneOfItsOwner() {
        final DescribeTalentUseCase describe = new DescribeTalentUseCase(talents);
        final Talent plain = Talent.write(ana, draft("Oficio"));
        final Talent told = Talent.write(ana, new Talent.Draft(TalentKind.TRADE, TalentCategory.HOME_REPAIR,
                "Plomera", "Arreglo fugas", Terms.PAID));
        talents.add(plain);
        talents.add(told);
        assertThat(describe.describe(ana, plain.id())).contains("Oficio");
        assertThat(describe.describe(ana, told.id())).contains("Plomera\nArreglo fugas");
        assertThat(describe.describe(luis, told.id())).isEmpty();
        assertThat(describe.describe(ana, UUID.randomUUID())).isEmpty();
    }

    @Test
    void eachPersonWritesOnlyTheirOwn() {
        church.given.remove(luis);
        rejected("CONSENT_NEEDED", () -> manage.add("luis", draft("Plomero")));
        final Talent talent = add("ana", "Plomera");
        assertThat(manage.list("ana").shown()).isTrue();
        assertThat(manage.list("luis")).isEqualTo(new ManageTalentsUseCase.Own(List.of(), false));
        manage.edit("ana", talent.id(), draft("Plomera de urgencias"), 1);
        rejected("TALENT_CHANGED", () -> manage.edit("ana", talent.id(), draft("Plomera"), 1));
        rejected("NOT_FOUND", () -> manage.delete("luis", talent.id()));
        talents.busy = true;
        rejected("TALENT_CHANGED", () -> manage.edit("ana", talent.id(), draft("Plomera"), 2));
        manage.delete("ana", talent.id());
        assertThat(manage.list("ana").talents()).isEmpty();
        for (int each = 0; each < Talent.MAX_PER_PERSON; each++) {
            manage.add("ana", draft("Oficio " + each));
        }
        rejected("TOO_MANY_TALENTS", () -> manage.add("ana", draft("Uno más")));
    }

    @Test
    void othersFindOnlyWhatEachPersonShows() {
        add("ana", "Plomera");
        assertThat(find.search("luis", ANY, null).found()).hasSize(1).first()
                .satisfies(found -> assertThat(found.owner().displayName()).isEqualTo("ana"));
        assertThat(find.ofPerson("luis", ana)).hasSize(1);
        assertThat(find.search("ana", ANY, null).found()).isEmpty();
        assertThat(find.ofPerson("ana", ana)).hasSize(1);

        church.apart = true;
        assertUnseen();
        church.apart = false;
        church.given.put(ana, Set.of(Purpose.PERSONAL_DATA, Purpose.COMMUNITY_PROFILE));
        assertUnseen();
        church.given.put(ana, Set.of(Purpose.COMMUNITY_TALENTS));
        church.hidden.add(ana);
        assertUnseen();
        church.outside.add(luis);
        rejected("COMMUNITY_ONLY", () -> find.search("luis", ANY, null));
        rejected("COMMUNITY_ONLY", () -> find.ofPerson("luis", ana));
    }

    @Test
    void theNeighborhoodFindsOnlyThoseWhoShowIt() {
        add("ana", "Plomera");
        add("luis", "Plomero");
        church.add("eva", null);
        assertThat(find.search("eva", near("laurelés"), null).found()).extracting(found -> found.owner().id())
                .containsExactly(ana);
        assertThat(find.search("eva", near("Belén"), null).found()).isEmpty();
    }

    @Test
    void theSearchContinuesWhereItStopped() {
        for (int person = 0; person < 3; person++) {
            final String name = "p" + person;
            church.add(name, null);
            for (int each = 0; each < 10; each++) {
                manage.add(name, draft("Oficio " + each));
            }
        }
        final FindTalentsUseCase.Page first = find.search("luis", ANY, null);
        assertThat(first.found()).hasSize(FindTalentsUseCase.PAGE);
        final FindTalentsUseCase.Page second = find.search("luis", ANY, first.next());
        assertThat(second.found()).hasSize(10).doesNotContainAnyElementsOf(first.found());
        assertThat(second.next()).isNull();
        assertThat(church.searches).isEqualTo(2);
    }

    @Test
    void aSearchAmongManyHiddenPeopleStopsAndCanGoOn() {
        for (int each = 0; each <= FindTalentsUseCase.BATCH * FindTalentsUseCase.MAX_BATCHES; each++) {
            talents.add(Talent.write(ana, draft("Oficio")));
        }
        church.hidden.add(ana);
        final FindTalentsUseCase.Page page = find.search("luis", ANY, null);
        assertThat(page.found()).isEmpty();
        assertThat(page.next()).isNotNull();
    }

    @Test
    void theOfficeConfirmsWithEvidenceAndNeverTheirOwn() {
        church.keepers.add(luis);
        final Talent talent = add("ana", "Plomera");
        manage.askReview("ana", talent.id());
        rejected("FORBIDDEN", () -> review.waiting("ana"));
        rejected("FORBIDDEN", () -> review.answer("ana", talent.id(), true, "Vi la tarjeta", 2));
        assertThat(review.waiting("luis")).singleElement()
                .satisfies(waiting -> assertThat(waiting.owner().id()).isEqualTo(ana));
        rejected("TALENT_CHANGED", () -> review.answer("luis", talent.id(), true, "Vi la tarjeta", 1));
        rejected("INVALID_TALENT", () -> review.answer("luis", talent.id(), true, " ", 2));
        review.answer("luis", talent.id(), true, "Vi la tarjeta", 2);
        assertThat(talents.findById(talent.id()).orElseThrow().review()).isEqualTo(ReviewStatus.VERIFIED);
        assertThat(talents.reviews).singleElement().satisfies(kept -> {
            assertThat(kept.reviewerId()).isEqualTo(luis);
            assertThat(kept.note()).isEqualTo("Vi la tarjeta");
        });
        final Talent own = add("luis", "Electricista");
        manage.askReview("luis", own.id());
        rejected("OWN_TALENT", () -> review.answer("luis", own.id(), true, "Vi la tarjeta", 2));
        rejected("NOT_FOUND", () -> review.answer("luis", UUID.randomUUID(), true, "Vi la tarjeta", 2));
    }

    @Test
    void aPhoneTravelsOnlyWhenItsOwnerGivesIt() {
        church.phones.put(luis, "+573000000001");
        final UUID talent = add("ana", "Plomera").id();
        connect.ask("luis", talent, MESSAGE, true);
        final UUID id = connect.list("ana").getFirst().connection().id();
        assertThat(connect.list("ana").getFirst().phone()).isNull();
        rejected("ALREADY_ASKED", () -> connect.ask("luis", talent, MESSAGE, false));
        assertThat(church.requests).isEqualTo(1);
        rejected("PHONE_NEEDED", () -> connect.answer("ana", id, true, null, true));
        rejected("NOT_FOUND", () -> connect.answer("luis", id, true, null, false));
        connect.answer("ana", id, true, "Claro", false);
        connect.result("ana", id, true);
        assertThat(connect.list("luis").getFirst().connection().toDone()).isTrue();
        assertThat(notices.all()).containsExactly(new SentNotices.Sent(NoticeKind.CONTACT_ASKED, ana),
                new SentNotices.Sent(NoticeKind.CONTACT_ANSWERED, luis));
        assertThat(connect.list("ana").getFirst().phone()).isEqualTo("+573000000001");
        assertThat(connect.list("luis").getFirst()).satisfies(contact -> {
            assertThat(contact.sent()).isTrue();
            assertThat(contact.phone()).isNull();
        });
        church.hidden.add(luis);
        assertThat(connect.list("ana").getFirst()).satisfies(contact -> {
            assertThat(contact.reachable()).isFalse();
            assertThat(contact.phone()).isNull();
        });
        church.hidden.clear();
        connect.end("luis", id);
        assertThat(connect.list("ana").getFirst().phone()).isNull();
        rejected("TALENT_CHANGED", () -> connect.end("luis", id));
    }

    @Test
    void nobodyReachesWhoTheyShouldNot() {
        final UUID talent = add("ana", "Plomera").id();
        rejected("PHONE_NEEDED", () -> connect.ask("luis", talent, MESSAGE, true));
        rejected("NOT_FOUND", () -> connect.ask("ana", talent, MESSAGE, false));
        rejected("NOT_FOUND", () -> connect.ask("luis", UUID.randomUUID(), MESSAGE, false));
        church.hidden.add(luis);
        rejected("PROFILE_NEEDED", () -> connect.ask("luis", talent, MESSAGE, false));
        church.hidden.clear();
        connect.ask("luis", talent, MESSAGE, false);
        final UUID id = connect.list("luis").getFirst().connection().id();
        church.add("eva", null);
        rejected("NOT_FOUND", () -> connect.answer("eva", id, true, null, false));
        church.hidden.add(luis);
        assertThat(connect.list("ana")).isEmpty();
        church.hidden.clear();
        church.apart = true;
        assertThat(connect.list("ana")).isEmpty();
        assertThat(connect.list("luis")).isEmpty();
        rejected("NOT_FOUND", () -> connect.answer("ana", id, true, null, false));
        rejected("NOT_FOUND", () -> connect.ask("luis", talent, MESSAGE, false));
        church.apart = false;
        connections.busy = true;
        rejected("TALENT_CHANGED", () -> connect.answer("ana", id, true, null, false));
        connections.all.clear();
        rejected("TALENT_CHANGED", () -> connect.ask("luis", talent, MESSAGE, false));
    }

    @Test
    void withdrawingErasesEverything() {
        connect.ask("luis", add("ana", "Plomera").id(), MESSAGE, false);
        new EraseTalentsUseCase(talents, connections).erase(ana);
        assertThat(talents.all).isEmpty();
        assertThat(connections.all).isEmpty();
    }

    private void assertUnseen() {
        assertThat(find.search("luis", ANY, null).found()).isEmpty();
        assertThat(find.ofPerson("luis", ana)).isEmpty();
    }

    private Talent add(String subject, String title) {
        manage.add(subject, draft(title));
        return manage.list(subject).talents().getLast();
    }

    private static Talent.Draft draft(String title) {
        return new Talent.Draft(TalentKind.TRADE, TalentCategory.HOME_REPAIR, title, null, Terms.PAID);
    }

    private static TalentSearch near(String neighborhood) {
        return new TalentSearch(null, null, null, null, neighborhood);
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    /** Everything that the other modules answer. */
    private static final class Church implements People, Quotas, CommunityProfiles, Consents, Safeguards {
        private final Map<String, Identity> bySubject = new HashMap<>();
        private final Map<UUID, String> neighborhoods = new HashMap<>();
        private final Map<UUID, String> phones = new HashMap<>();
        private final Map<UUID, Set<Purpose>> given = new HashMap<>();
        private final Set<UUID> hidden = new HashSet<>();
        private final Set<UUID> outside = new HashSet<>();
        private final Set<UUID> keepers = new HashSet<>();
        private boolean apart;
        private int searches;
        private int requests;

        UUID add(String subject, String neighborhood) {
            final UUID id = UUID.randomUUID();
            bySubject.put(subject, new Identity(id, subject, subject));
            neighborhoods.put(id, neighborhood);
            given.put(id, Set.of(Purpose.values()));
            return id;
        }

        @Override
        public int policyVersion() {
            return 1;
        }

        @Override
        public void askFamily(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Identity caller(String subject) {
            return bySubject.get(subject);
        }

        @Override
        public Identity recordKeeper(String subject) {
            final Identity caller = caller(subject);
            if (!keepers.contains(caller.id())) {
                throw new DomainException("FORBIDDEN", ErrorKind.FORBIDDEN, "No") {
                };
            }
            return caller;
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
            searches++;
        }

        @Override
        public void askForContact(String subject) {
            requests++;
        }

        @Override
        public Optional<CommunityMember> visible(UUID id) {
            return hidden.contains(id) ? Optional.empty() : findAll(List.of(id)).stream().findFirst()
                    .map(each -> new CommunityMember(id, each.displayName(), neighborhoods.get(id)));
        }

        @Override
        public Optional<String> phone(UUID id) {
            return Optional.ofNullable(phones.get(id));
        }

        @Override
        public Set<Purpose> given(UUID id) {
            return given.getOrDefault(id, Set.of());
        }

        @Override
        public Set<Purpose> givenUntilCommit(UUID id) {
            return given(id);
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

    private static final class Talents implements TalentRepository {
        private final Map<UUID, Talent> all = new LinkedHashMap<>();
        private final List<TalentReview> reviews = new ArrayList<>();
        private boolean busy;

        @Override
        public void add(Talent talent) {
            all.put(talent.id(), talent);
        }

        @Override
        public boolean update(Talent talent) {
            if (!busy) {
                all.put(talent.id(), talent);
            }
            return !busy;
        }

        @Override
        public void delete(UUID id) {
            all.remove(id);
        }

        @Override
        public void deleteAll(UUID accountId) {
            all.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public Optional<Talent> findById(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Talent> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public List<Talent> search(TalentSearch search, UUID after, int limit) {
            return all.values().stream().sorted(Comparator.comparing(Talent::id))
                    .filter(each -> after == null || each.id().compareTo(after) > 0).limit(limit).toList();
        }

        @Override
        public List<Talent> findAsked(int limit) {
            return all.values().stream().filter(each -> each.review() == ReviewStatus.ASKED).toList();
        }

        @Override
        public void record(TalentReview kept) {
            reviews.add(kept);
        }
    }

    private static final class Connections implements ConnectionRepository {
        private final Map<UUID, Connection> all = new LinkedHashMap<>();
        private boolean busy;

        @Override
        public boolean add(Connection connection) {
            if (!busy) {
                all.put(connection.id(), connection);
            }
            return !busy;
        }

        @Override
        public boolean update(Connection connection, ConnectionStatus expected) {
            return add(connection);
        }

        @Override
        public void saveResult(Connection connection, UUID person) {
            add(connection);
        }

        @Override
        public Optional<Connection> findById(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Connection> findByPerson(UUID id, int limit) {
            return all.values().stream().filter(each -> each.from().equals(id) || each.to().equals(id)).toList();
        }

        @Override
        public List<Connection> findBetween(UUID one, UUID other) {
            return findByPerson(one, 0).stream().filter(each -> each.other(one).equals(other)).toList();
        }

        @Override
        public void deleteAll(UUID id) {
            all.values().removeIf(each -> each.from().equals(id) || each.to().equals(id));
        }
    }

    private static final class Direct implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
