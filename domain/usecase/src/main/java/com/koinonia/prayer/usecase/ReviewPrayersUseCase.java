package com.koinonia.prayer.usecase;

import com.koinonia.access.Pastors;
import com.koinonia.access.People;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerEvent;
import com.koinonia.prayer.model.PrayerException;
import com.koinonia.prayer.model.gateways.PrayerRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** A pastor reads what is written for them, and what the community is about to see. */
public class ReviewPrayersUseCase {
    private final Pastors pastors;
    private final People people;
    private final PrayerRepository prayers;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReviewPrayersUseCase(Pastors pastors, People people, PrayerRepository prayers, Notices notices,
                                UnitOfWork unitOfWork, Clock clock) {
        this.pastors = pastors;
        this.people = people;
        this.prayers = prayers;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Waiting> waiting(String subject) {
        final Pastors.Pastor pastor = pastors.pastor(subject);
        return named(pastor, prayers.findWaiting(clock.instant()));
    }

    /** What the community reads now, to take away what should not be there. */
    public List<Waiting> published(String subject) {
        final Pastors.Pastor pastor = pastors.pastor(subject);
        return named(pastor, prayers.findShown(clock.instant(), PrayTogetherUseCase.SHOWN));
    }

    private List<Waiting> named(Pastors.Pastor pastor, List<Prayer> all) {
        final List<Prayer> found = all.stream().filter(each -> mayRead(pastor, each)).toList();
        final Map<UUID, String> names = new HashMap<>();
        people.findAll(found.stream().filter(each -> !each.anonymous()).map(Prayer::accountId).distinct().toList())
                .forEach(author -> names.put(author.id(), author.displayName()));
        return found.stream().map(each -> new Waiting(each, each.anonymous() ? null : names.get(each.accountId()),
                each.accountId().equals(pastor.id()))).toList();
    }

    public void publish(String subject, UUID id, int version) {
        decide(subject, id, version, PrayerEvent.Kind.PUBLISHED, each -> each.publish(clock.instant()));
    }

    public void giveBack(String subject, UUID id, String why, int version) {
        decide(subject, id, version, PrayerEvent.Kind.RETURNED, each -> each.giveBack(why, clock.instant()));
    }

    public void receive(String subject, UUID id, int version) {
        decide(subject, id, version, PrayerEvent.Kind.RECEIVED, each -> each.receive(clock.instant()));
    }

    private void decide(String subject, UUID id, int version, PrayerEvent.Kind kind, UnaryOperator<Prayer> change) {
        final Pastors.Pastor pastor = pastors.pastor(subject);
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            final Prayer current = prayers.find(id).filter(each -> mayRead(pastor, each))
                    .orElseThrow(PrayerException::notFound);
            if (current.accountId().equals(pastor.id())) {
                throw PrayerException.ownPrayer();
            }
            if (current.version() != version || !prayers.update(change.apply(current))) {
                throw PrayerException.changed();
            }
            prayers.log(new PrayerEvent(id, kind, pastor.id(), now));
            notices.send(NoticeKind.PRAYER_ANSWERED, List.of(current.accountId()));
            return id;
        });
    }

    /**
     * Who administers the application reviews what will be public, never what is for the pastors or for a group. A
     * pastor reads one of a group only when somebody there asked for it.
     */
    static boolean mayRead(Pastors.Pastor pastor, Prayer prayer) {
        return switch (prayer.audience()) {
            case COMMUNITY -> true;
            case PASTORS -> pastor.readsPrivate();
            case GROUP -> pastor.readsPrivate() && prayer.isInReview();
            case ONLY_ME -> false;
        };
    }

    /** @param author {@code null} when the author did not want to be named */
    public record Waiting(Prayer prayer, String author, boolean own) {
    }
}
