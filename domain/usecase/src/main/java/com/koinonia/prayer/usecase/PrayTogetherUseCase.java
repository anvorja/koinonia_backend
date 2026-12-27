package com.koinonia.prayer.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.groups.GroupMates;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerEvent;
import com.koinonia.prayer.model.PrayerException;
import com.koinonia.prayer.model.gateways.PrayerListRepository;
import com.koinonia.prayer.model.gateways.PrayerRepository;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/** What the community reads, and the list that each person keeps for themselves. */
public class PrayTogetherUseCase {
    static final int SHOWN = 200;
    private static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    private static final int REMINDER_HOUR = 8;

    private final People people;
    private final Pastors pastors;
    private final Quotas quotas;
    private final Safeguards safeguards;
    private final GroupMates mates;
    private final PrayerRepository prayers;
    private final PrayerListRepository lists;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public PrayTogetherUseCase(People people, Pastors pastors, Quotas quotas, Safeguards safeguards,
                               GroupMates mates, PrayerRepository prayers, PrayerListRepository lists, Notices notices,
                               UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.pastors = pastors;
        this.quotas = quotas;
        this.safeguards = safeguards;
        this.mates = mates;
        this.prayers = prayers;
        this.lists = lists;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Board view(String subject) {
        final UUID caller = requireCommunity(subject);
        final Set<UUID> saved = lists.saved(caller);
        final Map<UUID, Boolean> visible = new HashMap<>();
        final Map<UUID, String> groups = mates.groupsOf(caller);
        final Map<UUID, Set<UUID>> inside = new HashMap<>();
        groups.keySet().forEach(id -> inside.put(id, mates.peopleOf(id)));
        // Those of their groups go first: they are fewer, and closer.
        final List<Prayer> shown = Stream.concat(
                        prayers.findShownIn(groups.keySet(), clock.instant(), SHOWN).stream()
                                .filter(each -> inside.get(each.groupId()).contains(each.accountId())),
                        prayers.findShown(clock.instant(), SHOWN).stream())
                .filter(each -> visible.computeIfAbsent(each.accountId(), author -> isVisible(caller, author)))
                .toList();
        final Map<UUID, String> names = new HashMap<>();
        people.findAll(shown.stream().filter(each -> !each.anonymous()).map(Prayer::accountId).distinct().toList())
                .forEach(author -> names.put(author.id(), author.displayName()));
        return new Board(shown.stream().map(each -> new Shown(each, each.anonymous() ? null
                : names.get(each.accountId()), each.groupId() == null ? null : groups.get(each.groupId()),
                each.accountId().equals(caller), saved.contains(each.id()))).toList(),
                lists.isReminded(caller));
    }

    public void save(String subject, UUID id) {
        final UUID caller = requireCommunity(subject);
        requireShown(caller, id);
        lists.save(caller, id, clock.instant());
    }

    public void remove(String subject, UUID id) {
        lists.remove(people.caller(subject).id(), id);
    }

    public void remind(String subject, boolean wanted) {
        final UUID caller = people.caller(subject).id();
        if (wanted) {
            // This week began already: the first one arrives next Monday.
            lists.remind(caller, week(clock.instant().atZone(CHURCH)));
        } else {
            lists.stopReminding(caller);
        }
    }

    /** It stays visible: only a pastor takes it out. */
    public void flag(String subject, UUID id) {
        final UUID caller = requireCommunity(subject);
        quotas.askPrayer(subject);
        unitOfWork.run(() -> {
            final Prayer prayer = requireShown(caller, id);
            if (!prayer.flagged()) {
                final Instant now = clock.instant();
                final Prayer asked = prayer.flag(now);
                if (!prayers.update(asked)) {
                    throw PrayerException.changed();
                }
                prayers.log(new PrayerEvent(id, PrayerEvent.Kind.FLAGGED, caller, now));
                notices.send(NoticeKind.PRAYER_WAITING, pastors.all().stream()
                        .filter(each -> ReviewPrayersUseCase.mayRead(each, asked)).map(Pastors.Pastor::id)
                        .filter(each -> !each.equals(prayer.accountId())).toList());
            }
            return id;
        });
    }

    /** On Mondays, from the morning on. Repeating it does not remind anyone twice. */
    public int remindEveryone() {
        final Instant now = clock.instant();
        final ZonedDateTime here = now.atZone(CHURCH);
        if (here.getDayOfWeek() != DayOfWeek.MONDAY || here.getHour() < REMINDER_HOUR) {
            return 0;
        }
        return unitOfWork.run(() -> {
            final List<UUID> reminded = lists.takeForWeek(week(here), now).stream().filter(people::isInCommunity)
                    .toList();
            notices.send(NoticeKind.PRAYER_REMINDER, reminded);
            return reminded.size();
        });
    }

    private static LocalDate week(ZonedDateTime here) {
        return here.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private Prayer requireShown(UUID caller, UUID id) {
        final Optional<Prayer> found = prayers.find(id).filter(each -> each.isShown(clock.instant()));
        return found.filter(each -> isVisible(caller, each.accountId())).filter(each -> isShared(caller, each))
                .orElseThrow(PrayerException::notFound);
    }

    private boolean isShared(UUID caller, Prayer prayer) {
        return prayer.groupId() == null || mates.groupsOf(caller).containsKey(prayer.groupId())
                && mates.peopleOf(prayer.groupId()).contains(prayer.accountId());
    }

    /** The same rules with and without a name, so hiding it does not hide someone who was blocked. */
    private boolean isVisible(UUID caller, UUID author) {
        return caller.equals(author) || people.isInCommunity(author) && !safeguards.isProfileHidden(author)
                && !safeguards.areApart(caller, author);
    }

    private UUID requireCommunity(String subject) {
        final Identity caller = people.caller(subject);
        if (!people.isInCommunity(caller.id())) {
            throw PrayerException.onlyCommunity();
        }
        return caller.id();
    }

    /** @param reminded whether the caller wants a notice each week */
    public record Board(List<Shown> prayers, boolean reminded) {
    }

    /**
     * @param author {@code null} when the author did not want to be named
     * @param group  who else reads it; {@code null} when it is the whole community
     */
    public record Shown(Prayer prayer, String author, String group, boolean own, boolean saved) {
    }
}
