package com.koinonia.newcomers.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Welcomers;
import com.koinonia.access.Welcomers.Welcomer;
import com.koinonia.newcomers.model.Channel;
import com.koinonia.newcomers.model.Interest;
import com.koinonia.newcomers.model.NewcomerException;
import com.koinonia.newcomers.model.Request;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.model.WelcomeEvent;
import com.koinonia.newcomers.model.gateways.WelcomeRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** For the team. The phone and the message are only for who accompanies that person. */
public class AccompanyUseCase {
    static final Duration QUIET = Duration.ofDays(2);
    static final Duration FOLLOWED = Duration.ofDays(14);
    static final Duration KEPT = Duration.ofDays(180);

    private final People people;
    private final Welcomers welcomers;
    private final Safeguards safeguards;
    private final WelcomeRepository welcomes;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AccompanyUseCase(People people, Welcomers welcomers, Safeguards safeguards, WelcomeRepository welcomes,
                            Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.welcomers = welcomers;
        this.safeguards = safeguards;
        this.welcomes = welcomes;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Those who wait and those of the caller; for who coordinates, all of them. */
    public Desk desk(String subject) {
        final Welcomer caller = welcomers.welcomer(subject);
        final List<Welcome> seen = welcomes.findAll().stream().filter(each -> sees(caller, each)).toList();
        final Map<UUID, String> names = names(seen);
        return new Desk(seen.stream().map(each -> new Case(each,
                        each.accountId() == null ? each.guestName() : names.get(each.accountId()),
                        each.isWaiting() ? null : names.get(each.companionId()),
                        each.isWith(caller.person().id()))).toList(),
                caller.coordinates() ? welcomers.companions() : List.of());
    }

    /** For a visitor without the application. */
    public void register(String subject, Visitor visitor) {
        final UUID caller = welcomers.welcomer(subject).person().id();
        if (!visitor.allowed()) {
            throw NewcomerException.notAllowed();
        }
        final Welcome welcome = Welcome.register(visitor.name(),
                Request.of(visitor.channel(), visitor.phone(), visitor.interests(), null), clock.instant());
        unitOfWork.run(() -> {
            if (!welcomes.add(welcome)) {
                throw NewcomerException.alreadyWaiting();
            }
            log(welcome, WelcomeEvent.Kind.REGISTERED, caller);
            notices.send(NoticeKind.WELCOME_WAITING, welcomers.team().stream().map(Identity::id)
                    .filter(each -> !each.equals(caller)).toList());
            return welcome;
        });
    }

    /** @param companion {@code null} for the caller. Only who coordinates chooses someone else */
    public void give(String subject, UUID id, UUID companion, int version) {
        final Welcomer caller = welcomers.welcomer(subject);
        final UUID self = caller.person().id();
        final UUID chosen = companion == null ? self : companion;
        final Welcome current = current(caller, id, version);
        if (!caller.coordinates() && !(chosen.equals(self) && current.isWaiting())) {
            throw NewcomerException.cannotAccompany();
        }
        if (isApart(chosen, current) || welcomers.companions().stream().noneMatch(each -> each.id().equals(chosen))) {
            throw NewcomerException.cannotAccompany();
        }
        save(current.giveTo(chosen, clock.instant()), WelcomeEvent.Kind.ASSIGNED, self,
                chosen.equals(self) ? List.of() : List.of(chosen));
    }

    /** Someone else should do it. */
    public void release(String subject, UUID id, int version) {
        final Welcomer caller = welcomers.welcomer(subject);
        final Welcome current = current(caller, id, version);
        if (current.isWaiting()) {
            throw NewcomerException.changed();
        }
        save(current.release(clock.instant()), WelcomeEvent.Kind.RELEASED, caller.person().id(), List.of());
    }

    /** They talked. */
    public void contacted(String subject, UUID id, String nextStep, int version) {
        final Welcomer caller = welcomers.welcomer(subject);
        save(mine(caller, id, version).contacted(nextStep, clock.instant()), WelcomeEvent.Kind.CONTACTED,
                caller.person().id(), List.of());
    }

    /** They do not need it any more. Nothing about them is kept. */
    public void end(String subject, UUID id, int version) {
        final Welcomer caller = welcomers.welcomer(subject);
        final Welcome current = caller.coordinates() ? current(caller, id, version) : mine(caller, id, version);
        unitOfWork.run(() -> {
            delete(current, WelcomeEvent.Kind.ENDED, caller.person().id());
            tellPerson(current);
            return current;
        });
    }

    /** Whoever left the team accompanies nobody, nobody is forgotten, and what nobody touched is deleted. */
    public int review() {
        final Set<UUID> team = welcomers.team().stream().map(Identity::id).collect(Collectors.toSet());
        final Instant now = clock.instant();
        return unitOfWork.run(() -> {
            int changed = 0;
            for (final Welcome each : welcomes.findAll()) {
                if (each.changedAt().isBefore(now.minus(KEPT))) {
                    if (welcomes.delete(each.id(), each.version())) {
                        log(each, WelcomeEvent.Kind.EXPIRED, null);
                        changed++;
                    }
                } else if (!each.isWaiting() && !team.contains(each.companionId())
                        && welcomes.update(each.release(now))) {
                    log(each, WelcomeEvent.Kind.RELEASED, null);
                    notices.send(NoticeKind.WELCOME_WAITING, team);
                    changed++;
                }
            }
            return changed + remind(team, now);
        });
    }

    private int remind(Set<UUID> team, Instant now) {
        final List<Welcome> forgotten = welcomes.claimForgotten(now, now.minus(QUIET), now.minus(FOLLOWED));
        if (forgotten.stream().anyMatch(Welcome::isWaiting)) {
            notices.send(NoticeKind.WELCOME_WAITING, team);
        }
        final Set<UUID> companions = forgotten.stream().map(Welcome::companionId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (!companions.isEmpty()) {
            notices.send(NoticeKind.WELCOME_FOLLOW_UP, companions);
        }
        return forgotten.size();
    }

    private boolean sees(Welcomer caller, Welcome welcome) {
        final UUID self = caller.person().id();
        return !self.equals(welcome.accountId()) && !isApart(self, welcome)
                && (caller.coordinates() || welcome.isWaiting() || welcome.isWith(self));
    }

    private boolean isApart(UUID companion, Welcome welcome) {
        return welcome.accountId() != null && !companion.equals(welcome.accountId())
                && safeguards.areApart(companion, welcome.accountId());
    }

    private Welcome current(Welcomer caller, UUID id, int version) {
        final Welcome welcome = welcomes.find(id).filter(each -> sees(caller, each))
                .orElseThrow(NewcomerException::notFound);
        if (welcome.version() != version) {
            throw NewcomerException.changed();
        }
        return welcome;
    }

    private Welcome mine(Welcomer caller, UUID id, int version) {
        final Welcome welcome = current(caller, id, version);
        if (!welcome.isWith(caller.person().id())) {
            throw NewcomerException.notFound();
        }
        return welcome;
    }

    private void save(Welcome changed, WelcomeEvent.Kind kind, UUID by, List<UUID> chosen) {
        unitOfWork.run(() -> {
            if (!welcomes.update(changed)) {
                throw NewcomerException.changed();
            }
            log(changed, kind, by);
            if (!chosen.isEmpty()) {
                notices.send(NoticeKind.WELCOME_FOLLOW_UP, chosen);
            }
            tellPerson(changed);
            return changed;
        });
    }

    private void delete(Welcome welcome, WelcomeEvent.Kind kind, UUID by) {
        if (!welcomes.delete(welcome.id(), welcome.version())) {
            throw NewcomerException.changed();
        }
        log(welcome, kind, by);
    }

    private void tellPerson(Welcome welcome) {
        if (welcome.accountId() != null) {
            notices.send(NoticeKind.WELCOME_CHANGED, List.of(welcome.accountId()));
        }
    }

    private void log(Welcome welcome, WelcomeEvent.Kind kind, UUID by) {
        welcomes.log(new WelcomeEvent(welcome.id(), kind, by, welcome.companionId(), clock.instant()));
    }

    private Map<UUID, String> names(List<Welcome> seen) {
        final List<UUID> ids = seen.stream().flatMap(each -> Stream.of(each.accountId(), each.companionId())
                .filter(Objects::nonNull)).distinct().toList();
        return people.findAll(ids).stream().filter(each -> each.displayName() != null)
                .collect(Collectors.toMap(Identity::id, Identity::displayName));
    }

    /**
     * What the team writes. It is checked after the permission of who writes it.
     *
     * @param allowed the visitor is an adult and lets the church keep this and contact them
     */
    public record Visitor(String name, Channel channel, String phone, Set<Interest> interests, boolean allowed) {
        @Override
        public String toString() {
            return "Visitor[hidden]";
        }
    }

    /** @param team whom may be chosen; empty when the caller does not coordinate */
    public record Desk(List<Case> cases, List<Identity> team) {
    }

    /**
     * @param name      {@code null} when the person has not written it
     * @param companion {@code null} while they wait
     * @param mine      the caller accompanies them, and reads everything
     */
    public record Case(Welcome welcome, String name, String companion, boolean mine) {
    }
}
