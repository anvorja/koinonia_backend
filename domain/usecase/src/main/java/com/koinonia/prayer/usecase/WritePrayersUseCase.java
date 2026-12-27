package com.koinonia.prayer.usecase;

import com.koinonia.access.Pastors;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.groups.GroupMates;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.prayer.model.Audience;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerException;
import com.koinonia.prayer.model.gateways.PrayerRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Each person decides what to ask, who reads it and until when. */
public class WritePrayersUseCase {
    private final People people;
    private final Pastors pastors;
    private final Quotas quotas;
    private final Consents consents;
    private final GroupMates mates;
    private final PrayerRepository prayers;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public WritePrayersUseCase(People people, Pastors pastors, Quotas quotas, Consents consents,
                               GroupMates mates, PrayerRepository prayers, Notices notices,
                               UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.pastors = pastors;
        this.quotas = quotas;
        this.consents = consents;
        this.mates = mates;
        this.prayers = prayers;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Prayer> own(String subject) {
        return prayers.findByAccount(people.caller(subject).id());
    }

    /** Name of each group that this person may share one with. */
    public Map<UUID, String> groups(String subject) {
        return mates.groupsOf(people.caller(subject).id());
    }

    public Prayer write(String subject, Prayer.Draft draft) {
        final UUID caller = people.caller(subject).id();
        final Prayer prayer = Prayer.write(caller, draft, clock.instant());
        requireAudience(prayer);
        quotas.askPrayer(subject);
        return unitOfWork.run(() -> {
            requireConsent(caller);
            if (prayers.findByAccount(caller).size() >= Prayer.MAX_PER_PERSON) {
                throw PrayerException.tooMany();
            }
            prayers.add(prayer);
            tellPastors(prayer);
            return prayer;
        });
    }

    public void edit(String subject, UUID id, Prayer.Draft draft, int version) {
        final UUID caller = people.caller(subject).id();
        quotas.askPrayer(subject);
        change(caller, id, version, current -> {
            requireConsent(caller);
            final Prayer edited = current.edit(draft, clock.instant());
            requireAudience(edited);
            tellPastors(edited);
            return edited;
        });
    }

    public void renew(String subject, UUID id, int version) {
        final UUID caller = people.caller(subject).id();
        change(caller, id, version, current -> {
            requireAudience(current);
            return current.renew(clock.instant());
        });
    }

    public void end(String subject, UUID id, int version) {
        change(people.caller(subject).id(), id, version, current -> current.end(clock.instant()));
    }

    /** At once and for everybody. */
    public void delete(String subject, UUID id) {
        prayers.delete(own(people.caller(subject).id(), id).id());
    }

    private void change(UUID caller, UUID id, int version, UnaryOperator<Prayer> change) {
        unitOfWork.run(() -> {
            final Prayer current = own(caller, id);
            if (current.version() != version || !prayers.update(change.apply(current))) {
                throw PrayerException.changed();
            }
            return id;
        });
    }

    private Prayer own(UUID caller, UUID id) {
        return prayers.find(id).filter(each -> each.accountId().equals(caller)).orElseThrow(PrayerException::notFound);
    }

    private void requireAudience(Prayer prayer) {
        if (prayer.audience() == Audience.COMMUNITY && !people.isInCommunity(prayer.accountId())) {
            throw PrayerException.onlyCommunity();
        }
        if (prayer.audience() == Audience.GROUP
                && !mates.groupsOf(prayer.accountId()).containsKey(prayer.groupId())) {
            throw PrayerException.notInGroup();
        }
    }

    private void requireConsent(UUID caller) {
        if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
            throw PrayerException.consentNeeded();
        }
    }

    private void tellPastors(Prayer prayer) {
        if (prayer.audience() == Audience.PASTORS || prayer.isInReview()) {
            notices.send(NoticeKind.PRAYER_WAITING, pastors.all().stream()
                    .filter(each -> ReviewPrayersUseCase.mayRead(each, prayer)).map(Pastors.Pastor::id)
                    .filter(each -> !each.equals(prayer.accountId())).toList());
        }
    }
}
