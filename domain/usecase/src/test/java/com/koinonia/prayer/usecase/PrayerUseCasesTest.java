package com.koinonia.prayer.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.groups.GroupMates;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.prayer.model.Audience;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerEvent;
import com.koinonia.prayer.model.PrayerStatus;
import com.koinonia.prayer.model.gateways.PrayerListRepository;
import com.koinonia.prayer.model.gateways.PrayerRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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

class PrayerUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };

    private final Church church = new Church();
    private final Prayers prayers = new Prayers();
    private final Lists lists = new Lists(prayers);
    private final SentNotices notices = new SentNotices();
    /** A Saturday. */
    private final Moment clock = new Moment(Instant.parse("2026-12-26T15:00:00Z"));
    private final WritePrayersUseCase write = new WritePrayersUseCase(church, church, church, church, church,
            prayers, notices, DIRECT, clock);
    private final PrayTogetherUseCase together = new PrayTogetherUseCase(church, church, church, church, church,
            prayers, lists, notices, DIRECT, clock);
    private final ReviewPrayersUseCase review = new ReviewPrayersUseCase(church, church, prayers, notices, DIRECT,
            clock);
    private final ErasePrayersUseCase erase = new ErasePrayersUseCase(prayers, lists, clock);
    private UUID ana;
    private UUID beto;
    private UUID pastor;
    private UUID boss;

    @BeforeEach
    void aCommunityWithAPastor() {
        ana = church.add("ana");
        beto = church.add("beto");
        pastor = church.add("pastor");
        boss = church.add("boss");
        church.pastors.put(pastor, true);
        church.pastors.put(boss, false);
    }

    @Test
    void whatTheCommunityAlreadyReadsCanBeTakenAway() {
        final UUID id = write("ana", Audience.COMMUNITY, false);
        assertThat(review.published("boss")).isEmpty();
        review.publish("pastor", id, 1);
        assertThat(review.published("boss")).singleElement()
                .satisfies(each -> assertThat(each.author()).isEqualTo("ana"));
        rejected("FORBIDDEN", () -> review.published("ana"));
        review.giveBack("boss", id, "Cuenta algo privado", 2);
        assertThat(together.view("beto").prayers()).isEmpty();
        assertThat(review.published("boss")).isEmpty();
        assertThat(told(NoticeKind.PRAYER_ANSWERED)).contains(ana);
    }

    @Test
    void theCommunityReadsItOnlyAfterAPastor() {
        final UUID id = write("ana", Audience.COMMUNITY, false);
        assertThat(told(NoticeKind.PRAYER_WAITING)).containsExactlyInAnyOrder(pastor, boss);
        assertThat(together.view("beto").prayers()).isEmpty();
        assertThat(review.waiting("boss")).singleElement().satisfies(each -> {
            assertThat(each.author()).isEqualTo("ana");
            assertThat(each.own()).isFalse();
        });
        review.publish("boss", id, 1);
        assertThat(told(NoticeKind.PRAYER_ANSWERED)).containsExactly(ana);
        assertThat(together.view("beto").prayers()).singleElement().satisfies(each -> {
            assertThat(each.author()).isEqualTo("ana");
            assertThat(each.own()).isFalse();
        });
        assertThat(together.view("ana").prayers().getFirst().own()).isTrue();
        assertThat(review.waiting("pastor")).isEmpty();
        clock.now = clock.now.plus(Duration.ofDays(6));
        write.renew("ana", id, 2);
        clock.now = clock.now.plus(Duration.ofDays(6));
        assertThat(together.view("beto").prayers()).hasSize(1);
        clock.now = clock.now.plus(Duration.ofDays(1));
        assertThat(together.view("beto").prayers()).isEmpty();
    }

    @Test
    void whoIsNotNamedIsNotNamedToAnyone() {
        final UUID id = write("ana", Audience.COMMUNITY, true);
        assertThat(review.waiting("pastor").getFirst().author()).isNull();
        review.publish("pastor", id, 1);
        assertThat(together.view("beto").prayers().getFirst().author()).isNull();
        write("ana", Audience.PASTORS, true);
        assertThat(review.waiting("pastor").getFirst().author()).isNull();
    }

    @Test
    void whatIsForThePastorsIsNeverForTheAdministrator() {
        final UUID id = write("ana", Audience.PASTORS, false);
        assertThat(told(NoticeKind.PRAYER_WAITING)).containsExactly(pastor);
        assertThat(review.waiting("boss")).isEmpty();
        rejected("NOT_FOUND", () -> review.receive("boss", id, 1));
        rejected("NOT_FOUND", () -> together.save("beto", id));
        rejected("FORBIDDEN", () -> review.waiting("ana"));
        assertThat(review.waiting("pastor").getFirst().author()).isEqualTo("ana");
        review.receive("pastor", id, 1);
        assertThat(write.own("ana").getFirst().status()).isEqualTo(PrayerStatus.RECEIVED);
        assertThat(prayers.kinds()).containsExactly(PrayerEvent.Kind.RECEIVED);
    }

    @Test
    void whatIsPrivateIsForNobodyElse() {
        final UUID id = write("ana", Audience.ONLY_ME, false);
        assertThat(notices.all()).isEmpty();
        assertThat(review.waiting("pastor")).isEmpty();
        rejected("NOT_FOUND", () -> review.receive("pastor", id, 1));
        rejected("NOT_FOUND", () -> write.end("beto", id, 1));
        rejected("NOT_FOUND", () -> write.delete("beto", id));
        write.end("ana", id, 1);
        write.delete("ana", id);
        assertThat(write.own("ana")).isEmpty();
    }

    @Test
    void aPastorDoesNotDecideTheirOwnNorAnOldVersion() {
        final UUID own = write("pastor", Audience.COMMUNITY, false);
        assertThat(told(NoticeKind.PRAYER_WAITING)).containsExactly(boss);
        assertThat(review.waiting("pastor").getFirst().own()).isTrue();
        rejected("OWN_PRAYER", () -> review.publish("pastor", own, 1));
        rejected("PRAYER_CHANGED", () -> review.publish("boss", own, 7));
        prayers.busy = true;
        rejected("PRAYER_CHANGED", () -> review.publish("boss", own, 1));
        rejected("PRAYER_CHANGED", () -> write.end("pastor", own, 1));
    }

    @Test
    void aReturnedOneIsWrittenAgain() {
        final UUID id = write("ana", Audience.COMMUNITY, false);
        review.giveBack("pastor", id, "Quita el nombre de tu vecina", 1);
        assertThat(write.own("ana").getFirst().note()).isEqualTo("Quita el nombre de tu vecina");
        write.edit("ana", id, draft(Audience.COMMUNITY, false), 2);
        assertThat(review.waiting("pastor")).hasSize(1);
        rejected("PRAYER_CHANGED", () -> write.edit("ana", id, draft(Audience.ONLY_ME, false), 2));
    }

    @Test
    void whoIsApartHiddenOrOutIsNotSeen() {
        final UUID id = published("ana");
        church.apart = true;
        assertThat(together.view("beto").prayers()).isEmpty();
        rejected("NOT_FOUND", () -> together.save("beto", id));
        church.apart = false;
        church.hidden.add(ana);
        assertThat(together.view("beto").prayers()).isEmpty();
        church.hidden.clear();
        church.outside.add(ana);
        assertThat(together.view("beto").prayers()).isEmpty();
        rejected("COMMUNITY_ONLY", () -> together.view("ana"));
        rejected("COMMUNITY_ONLY", () -> write("ana", Audience.COMMUNITY, false));
        rejected("COMMUNITY_ONLY", () -> write.renew("ana", id, 2));
        write("ana", Audience.PASTORS, false);
    }

    @Test
    void flaggingAsksForAnotherLookOnce() {
        final UUID id = published("ana");
        final int before = told(NoticeKind.PRAYER_WAITING).size();
        together.flag("beto", id);
        together.flag("beto", id);
        assertThat(told(NoticeKind.PRAYER_WAITING)).hasSize(before + 2);
        assertThat(together.view("beto").prayers()).hasSize(1);
        assertThat(review.waiting("pastor").getFirst().prayer().flagged()).isTrue();
        review.publish("pastor", id, 3);
        prayers.busy = true;
        rejected("PRAYER_CHANGED", () -> together.flag("beto", id));
    }

    @Test
    void theListIsPrivateAndTheReminderIsWeekly() {
        final UUID id = published("ana");
        together.save("beto", id);
        assertThat(together.view("beto").prayers().getFirst().saved()).isTrue();
        assertThat(together.view("ana").prayers().getFirst().saved()).isFalse();
        together.remind("beto", true);
        together.remind("ana", true);
        assertThat(together.view("beto").reminded()).isTrue();
        assertThat(together.remindEveryone()).isZero();
        clock.now = Instant.parse("2026-12-28T12:59:00Z");
        assertThat(together.remindEveryone()).isZero();
        clock.now = Instant.parse("2026-12-28T13:00:00Z");
        assertThat(together.remindEveryone()).isOne();
        assertThat(together.remindEveryone()).isZero();
        assertThat(told(NoticeKind.PRAYER_REMINDER)).containsExactly(beto);
        together.remove("beto", id);
        together.remind("beto", false);
        assertThat(together.view("beto").reminded()).isFalse();
        assertThat(lists.saved(beto)).isEmpty();
    }

    @Test
    void needsConsentAndHasAMaximum() {
        church.consents.clear();
        rejected("CONSENT_NEEDED", () -> write("ana", Audience.ONLY_ME, false));
        church.consents.add(Purpose.PERSONAL_DATA);
        for (int each = 0; each < Prayer.MAX_PER_PERSON; each++) {
            write("ana", Audience.ONLY_ME, false);
        }
        rejected("TOO_MANY_PRAYERS", () -> write("ana", Audience.ONLY_ME, false));
        assertThat(church.asked).isEqualTo(Prayer.MAX_PER_PERSON + 2);
    }

    @Test
    void nothingStaysLongerThanNeeded() {
        published("ana");
        final UUID ended = write("beto", Audience.ONLY_ME, false);
        write.end("beto", ended, 1);
        together.remind("ana", true);
        erase.erase(ana);
        assertThat(write.own("ana")).isEmpty();
        assertThat(lists.isReminded(ana)).isFalse();
        assertThat(erase.deleteOld()).isZero();
        clock.now = clock.now.plus(Duration.ofDays(91));
        assertThat(erase.deleteOld()).isOne();
    }

    @Test
    void aGroupReadsItsOwnAndAPastorOnlyIfTheyAsk() {
        final UUID group = UUID.randomUUID();
        church.mates.put(ana, group);
        church.mates.put(beto, group);
        rejected("NOT_IN_GROUP", () -> write.write("pastor", shared(group)));
        assertThat(write.groups("ana")).containsEntry(group, "Norte");
        final UUID id = write.write("ana", shared(group)).id();
        assertThat(notices.all()).isEmpty();
        assertThat(together.view("beto").prayers()).singleElement()
                .satisfies(each -> assertThat(each.group()).isEqualTo("Norte"));
        assertThat(together.view("pastor").prayers()).isEmpty();
        rejected("NOT_FOUND", () -> together.save("pastor", id));
        rejected("NOT_FOUND", () -> review.giveBack("pastor", id, "Quita el nombre", 1));
        assertThat(review.waiting("pastor")).isEmpty();
        together.save("beto", id);
        together.flag("beto", id);
        assertThat(told(NoticeKind.PRAYER_WAITING)).containsExactly(pastor);
        assertThat(review.waiting("boss")).isEmpty();
        assertThat(review.waiting("pastor")).hasSize(1);
        review.giveBack("pastor", id, "Quita el nombre", 2);
        assertThat(together.view("beto").prayers()).isEmpty();
        write.edit("ana", id, shared(group), 3);
        assertThat(together.view("beto").prayers()).isEmpty();
        assertThat(told(NoticeKind.PRAYER_WAITING)).containsExactly(pastor, pastor);
        review.publish("pastor", id, 4);
        assertThat(together.view("beto").prayers()).hasSize(1);
        church.mates.remove(ana);
        assertThat(together.view("beto").prayers()).isEmpty();
        rejected("NOT_FOUND", () -> together.save("beto", id));
        rejected("NOT_IN_GROUP", () -> write.renew("ana", id, 5));
    }

    private static Prayer.Draft shared(UUID group) {
        return new Prayer.Draft(Audience.GROUP, group, false, "Por mi salud", null);
    }

    private UUID published(String subject) {
        final UUID id = write(subject, Audience.COMMUNITY, false);
        review.publish("pastor", id, 1);
        return id;
    }

    private UUID write(String subject, Audience audience, boolean anonymous) {
        return write.write(subject, draft(audience, anonymous)).id();
    }

    private static Prayer.Draft draft(Audience audience, boolean anonymous) {
        return new Prayer.Draft(audience, null, anonymous, "Por mi salud", null);
    }

    private List<UUID> told(NoticeKind kind) {
        return notices.all().stream().filter(each -> each.kind() == kind).map(SentNotices.Sent::accountId).toList();
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static final class Moment extends Clock {
        private Instant now;

        Moment(Instant now) {
            this.now = now;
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
    private static final class Church implements People, Pastors, Quotas, Consents, Safeguards,
            GroupMates {
        private final Map<String, Identity> bySubject = new HashMap<>();
        /** Whether each one reads what is only for the pastors. */
        private final Map<UUID, Boolean> pastors = new LinkedHashMap<>();
        private final Set<UUID> outside = new HashSet<>();
        private final Set<UUID> hidden = new HashSet<>();
        private final Set<Purpose> consents = EnumSet.of(Purpose.PERSONAL_DATA);
        private final Map<UUID, UUID> mates = new HashMap<>();
        private boolean apart;
        private int asked;

        @Override
        public Map<UUID, String> groupsOf(UUID accountId) {
            return mates.containsKey(accountId) ? Map.of(mates.get(accountId), "Norte") : Map.of();
        }

        @Override
        public Set<UUID> peopleOf(UUID groupId) {
            return mates.keySet();
        }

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
        public Pastor pastor(String subject) {
            return all().stream().filter(each -> each.id().equals(caller(subject).id())).findFirst()
                    .orElseThrow(() -> new DomainException("FORBIDDEN", ErrorKind.FORBIDDEN, "No") {
                    });
        }

        @Override
        public List<Pastor> all() {
            return pastors.entrySet().stream().map(each -> new Pastor(each.getKey(), each.getValue())).toList();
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
            asked++;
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
            return hidden.contains(accountId);
        }
    }

    private static final class Prayers implements PrayerRepository {
        private final Map<UUID, Prayer> all = new LinkedHashMap<>();
        private final List<PrayerEvent> events = new ArrayList<>();
        private boolean busy;

        List<PrayerEvent.Kind> kinds() {
            return events.stream().map(PrayerEvent::kind).toList();
        }

        @Override
        public Optional<Prayer> find(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public List<Prayer> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public List<Prayer> findShown(Instant now, int limit) {
            return all.values().stream().filter(each -> each.isShown(now) && each.groupId() == null).limit(limit)
                    .toList();
        }

        @Override
        public List<Prayer> findShownIn(Collection<UUID> groupIds, Instant now, int limit) {
            return all.values().stream().filter(each -> each.isShown(now) && each.groupId() != null)
                    .filter(each -> groupIds.contains(each.groupId()))
                    .limit(limit).toList();
        }

        @Override
        public List<Prayer> findWaiting(Instant now) {
            return all.values().stream().filter(each -> each.status() == PrayerStatus.IN_REVIEW
                    || each.status() == PrayerStatus.OPEN || each.flagged() && each.isShown(now)).toList();
        }

        @Override
        public void add(Prayer prayer) {
            all.put(prayer.id(), prayer);
        }

        @Override
        public boolean update(Prayer prayer) {
            if (!busy) {
                all.put(prayer.id(), prayer);
            }
            return !busy;
        }

        @Override
        public void delete(UUID id) {
            all.remove(id);
        }

        @Override
        public void log(PrayerEvent event) {
            events.add(event);
        }

        @Override
        public void deleteAll(UUID accountId) {
            all.values().removeIf(each -> each.accountId().equals(accountId));
        }

        @Override
        public int deleteEndedBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> each.status() == PrayerStatus.ENDED && each.changedAt().isBefore(when));
            return before - all.size();
        }
    }

    private static final class Lists implements PrayerListRepository {
        private final Prayers prayers;
        private final Map<UUID, Set<UUID>> saved = new HashMap<>();
        private final Map<UUID, LocalDate> reminders = new HashMap<>();

        Lists(Prayers prayers) {
            this.prayers = prayers;
        }

        @Override
        public Set<UUID> saved(UUID accountId) {
            return saved.getOrDefault(accountId, Set.of());
        }

        @Override
        public void save(UUID accountId, UUID prayerId, Instant when) {
            saved.computeIfAbsent(accountId, id -> new HashSet<>()).add(prayerId);
        }

        @Override
        public void remove(UUID accountId, UUID prayerId) {
            saved.get(accountId).remove(prayerId);
        }

        @Override
        public boolean isReminded(UUID accountId) {
            return reminders.containsKey(accountId);
        }

        @Override
        public void remind(UUID accountId, LocalDate week) {
            reminders.putIfAbsent(accountId, week);
        }

        @Override
        public void stopReminding(UUID accountId) {
            reminders.remove(accountId);
        }

        @Override
        public List<UUID> takeForWeek(LocalDate week, Instant now) {
            final List<UUID> taken = reminders.entrySet().stream().filter(each -> each.getValue().isBefore(week)
                    && saved(each.getKey()).stream().anyMatch(id -> prayers.all.get(id).isShown(now)))
                    .map(Map.Entry::getKey).toList();
            taken.forEach(id -> reminders.put(id, week));
            return taken;
        }

        @Override
        public void deleteAll(UUID accountId) {
            saved.remove(accountId);
            reminders.remove(accountId);
        }
    }
}
