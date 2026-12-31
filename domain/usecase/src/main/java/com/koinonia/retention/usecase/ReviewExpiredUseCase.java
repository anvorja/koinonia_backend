package com.koinonia.retention.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.retention.model.Erasure;
import com.koinonia.retention.model.Expired;
import com.koinonia.retention.model.RetentionException;
import com.koinonia.retention.model.gateways.ExpiredData;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Nothing that the church keeps is erased by itself when its time comes: who runs the platform is told, sees how many
 * there are, never whose, and accepts.
 */
public class ReviewExpiredUseCase {
    private static final int SHOWN = 20;
    private static final Duration AGAIN = Duration.ofDays(7);

    private final Supervision supervision;
    private final People people;
    private final ExpiredData data;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReviewExpiredUseCase(Supervision supervision, People people, ExpiredData data, Notices notices,
                                UnitOfWork unitOfWork, Clock clock) {
        this.supervision = supervision;
        this.people = people;
        this.data = data;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Review read(String subject) {
        supervision.check(subject);
        return new Review(Stream.of(Expired.values()).map(each -> new Due(each, data.count(each))).toList(),
                data.findLast(SHOWN));
    }

    /**
     * @param name     of an {@link Expired}. It is read after knowing that they may
     * @param amount   the one they read: if it is another one now, they must look again
     * @param accepted that it cannot be undone
     */
    public void erase(String subject, String name, int amount, boolean accepted) {
        supervision.check(subject);
        final Expired kind = Stream.of(Expired.values()).filter(each -> each.name().equals(name)).findFirst()
                .orElseThrow(RetentionException::notAccepted);
        if (!accepted || amount < 1) {
            throw RetentionException.notAccepted();
        }
        if (!data.erase(kind, amount, people.caller(subject).id())) {
            throw RetentionException.changed();
        }
    }

    /** Once a week while something waits. */
    public boolean remind() {
        final Instant now = clock.instant();
        return unitOfWork.run(() -> {
            final List<UUID> who = supervision.supervisors();
            if (who.isEmpty() || data.lastReminder().filter(last -> last.isAfter(now.minus(AGAIN))).isPresent()
                    || Stream.of(Expired.values()).noneMatch(each -> data.count(each) > 0)) {
                return false;
            }
            notices.send(NoticeKind.ERASURE_WAITING, who);
            data.reminded(now);
            return true;
        });
    }

    public record Due(Expired kind, int amount) {
    }

    public record Review(List<Due> due, List<Erasure> done) {
    }
}
