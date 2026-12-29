package com.koinonia.family.usecase;

import com.koinonia.access.Identity;
import com.koinonia.family.model.FamilyException;
import com.koinonia.family.model.HomeStay;
import com.koinonia.family.model.Tie;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.TieStatus;
import com.koinonia.family.model.gateways.HomeRepository;
import com.koinonia.family.model.gateways.TieRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** What ended: each person reads only their own, may delete it, and it is forgotten after a year. */
public class ReadFamilyHistoryUseCase {
    static final Duration KEPT = Duration.ofDays(365);

    private final MeetFamilyUseCase meet;
    private final TieRepository ties;
    private final HomeRepository homes;
    private final Clock clock;

    public ReadFamilyHistoryUseCase(MeetFamilyUseCase meet, TieRepository ties, HomeRepository homes, Clock clock) {
        this.meet = meet;
        this.ties = ties;
        this.homes = homes;
        this.clock = clock;
    }

    /** The last to end goes first. Whoever is blocked or left the community is not named. */
    public List<Past> list(String subject) {
        final UUID caller = meet.caller(subject);
        final Instant oldest = clock.instant().minus(KEPT);
        final List<Tie> ended = ties.findEnded(caller);
        final Map<UUID, Identity> names = meet.names(caller, ended.stream().map(each -> each.other(caller)).toList());
        return Stream.concat(
                        ended.stream().filter(each -> names.containsKey(each.other(caller)))
                                .map(each -> new Past(each.id(), names.get(each.other(caller)).displayName(),
                                        each.kindFor(caller), each.confirmedAt(), each.decidedAt())),
                        homes.findStays(caller).stream().map(each ->
                                new Past(each.id(), each.home(), null, each.since(), each.until())))
                .filter(each -> each.until().isAfter(oldest))
                .sorted(Comparator.comparing(Past::until).reversed()).toList();
    }

    /** An ended tie belongs to both, so it is deleted for both. */
    public void delete(String subject, UUID id) {
        final UUID caller = meet.caller(subject);
        final boolean stay = homes.findStays(caller).stream().map(HomeStay::id).anyMatch(id::equals);
        if (stay) {
            homes.deleteStay(id);
            return;
        }
        ties.delete(ties.findById(id).filter(each -> each.involves(caller) && each.status() == TieStatus.ENDED)
                .orElseThrow(FamilyException::notFound).id());
    }

    /** @return how many were forgotten */
    public int deleteOld() {
        final Instant now = clock.instant();
        return ties.deleteOld(now.minus(KEPT), now.minus(Tie.REST)) + homes.deleteStaysBefore(now.minus(KEPT));
    }

    /**
     * @param name the other person, or the home
     * @param kind what that person was to the caller; {@code null} for a home
     */
    public record Past(UUID id, String name, TieKind kind, Instant since, Instant until) {
    }
}
