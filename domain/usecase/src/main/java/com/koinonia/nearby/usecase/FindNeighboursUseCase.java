package com.koinonia.nearby.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.nearby.model.Closeness;
import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.NearbyException;
import com.koinonia.nearby.model.Place;
import com.koinonia.nearby.model.gateways.HomePointRepository;
import com.koinonia.people.CommunityMember;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Who lives near the caller. They always search from their own home and only while they appear too, so nobody looks
 * at others from any place without being seen.
 */
public class FindNeighboursUseCase {
    static final int MAX_FOUND = 100;
    private static final int AT_ONCE = 150;

    private final People people;
    private final Quotas quotas;
    private final CommunityProfiles profiles;
    private final Consents consents;
    private final Safeguards safeguards;
    private final HomePointRepository homes;
    private final UnitOfWork unitOfWork;
    private final RandomGenerator random;
    private final Clock clock;

    public FindNeighboursUseCase(People people, Quotas quotas, CommunityProfiles profiles, Consents consents,
                                 Safeguards safeguards, HomePointRepository homes, UnitOfWork unitOfWork,
                                 RandomGenerator random, Clock clock) {
        this.people = people;
        this.quotas = quotas;
        this.profiles = profiles;
        this.consents = consents;
        this.safeguards = safeguards;
        this.homes = homes;
        this.unitOfWork = unitOfWork;
        this.random = random;
        this.clock = clock;
    }

    public Own own(String subject) {
        final UUID caller = people.caller(subject).id();
        final Optional<HomePoint> home = homes.find(caller);
        return new Own(need(caller, home.isPresent()), home);
    }

    /** Marking the home shows nothing: appearing is a separate decision. */
    public void mark(String subject, double latitude, double longitude) {
        final UUID caller = people.caller(subject).id();
        final Place home = Place.home(latitude, longitude);
        // Few changes: with many, someone could compare points until they find where another person lives.
        quotas.moveHome(subject);
        unitOfWork.run(() -> {
            if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
                throw NearbyException.notReady(Need.CONSENT.message);
            }
            final List<HomePoint> neighbours = homes.findLivingIn(home.around(HomePoint.SAME_BUILDING)).stream()
                    .filter(each -> !each.accountId().equals(caller)).toList();
            final HomePoint marked = HomePoint.mark(caller, home, homes.find(caller).orElse(null), neighbours,
                    random, clock.instant());
            homes.save(marked);
            return marked;
        });
    }

    public void forget(String subject) {
        homes.delete(people.caller(subject).id());
    }

    public Search search(String subject, Closeness within) {
        final UUID caller = people.caller(subject).id();
        final Optional<HomePoint> own = homes.find(caller);
        final Need need = need(caller, own.isPresent());
        if (need != null) {
            throw NearbyException.notReady(need.message);
        }
        quotas.searchNearby(subject);
        final Place from = own.orElseThrow().home();
        final List<HomePoint> candidates = homes.findShownIn(from.around(within.meters())).stream()
                .filter(each -> !each.accountId().equals(caller))
                .filter(each -> from.distanceTo(each.shown()) <= within.meters())
                .sorted(Comparator.comparingDouble(each -> from.distanceTo(each.shown()))).toList();
        final List<Neighbour> found = new ArrayList<>();
        // Some at a time: the closest ones are usually enough.
        for (int start = 0; start < candidates.size(); start += AT_ONCE) {
            final List<HomePoint> some = candidates.subList(start, Math.min(start + AT_ONCE, candidates.size()));
            final Map<UUID, CommunityMember> visible = visibleTo(caller, some.stream().map(HomePoint::accountId)
                    .toList());
            for (final HomePoint each : some) {
                final CommunityMember member = visible.get(each.accountId());
                if (member != null) {
                    if (found.size() == MAX_FOUND) {
                        return new Search(found, true);
                    }
                    found.add(new Neighbour(member, each.shown(), Closeness.of(from.distanceTo(each.shown()))));
                }
            }
        }
        return new Search(found, false);
    }

    /** Asked again on each search. */
    private Map<UUID, CommunityMember> visibleTo(UUID caller, List<UUID> others) {
        final Map<UUID, Set<Purpose>> given = consents.givenBy(others);
        final Set<UUID> apart = safeguards.apartFrom(caller, others);
        return profiles.visibleAmong(others.stream().filter(each -> given.get(each).contains(Purpose.COMMUNITY_NEARBY))
                .filter(each -> !apart.contains(each)).toList());
    }

    private Need need(UUID caller, boolean marked) {
        if (!people.isInCommunity(caller)) {
            return Need.VERIFICATION;
        }
        final Set<Purpose> given = consents.given(caller);
        if (!given.contains(Purpose.PERSONAL_DATA)) {
            return Need.CONSENT;
        }
        if (!marked) {
            return Need.HOME;
        }
        if (!given.contains(Purpose.COMMUNITY_NEARBY)) {
            return Need.APPEAR;
        }
        return profiles.visible(caller).isPresent() ? null : Need.PROFILE;
    }

    /** What is missing, in the order in which it is done. */
    public enum Need {
        VERIFICATION("Esto se abre cuando la iglesia verifica tu cuenta."),
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        HOME("Primero marca en el mapa dónde vives."),
        APPEAR("Para ver quién vive cerca, activa «Aparecer en Cerca de Ti» en Privacidad."),
        PROFILE("Tu perfil todavía no se muestra. Revisa tu fecha de nacimiento en «Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }

    /** @param need {@code null} when nothing is missing */
    public record Own(Need need, Optional<HomePoint> home) {
    }

    /** @param point the one that stands for the home, never the home */
    public record Neighbour(CommunityMember member, Place point, Closeness closeness) {
    }

    /** @param more there are others, farther away */
    public record Search(List<Neighbour> found, boolean more) {
    }
}
