package com.koinonia.nearby.usecase;

import com.koinonia.access.Supervision;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.nearby.ShownHomes;
import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.Place;
import com.koinonia.nearby.model.gateways.HomePointRepository;
import com.koinonia.people.CommunityMember;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the community sees of each other, for who runs the platform. They have no home here: they get the same points
 * as anyone, only of who chose to appear, and never where someone lives.
 */
public class WatchNeighboursUseCase implements ShownHomes {
    static final int MAX_HOMES = 1000;

    private final Supervision supervision;
    private final CommunityProfiles profiles;
    private final Consents consents;
    private final HomePointRepository homes;

    public WatchNeighboursUseCase(Supervision supervision, CommunityProfiles profiles, Consents consents,
                                  HomePointRepository homes) {
        this.supervision = supervision;
        this.profiles = profiles;
        this.consents = consents;
        this.homes = homes;
    }

    public Watch everyone(String subject) {
        supervision.check(subject);
        final List<HomePoint> all = homes.findAll(MAX_HOMES + 1);
        return new Watch(shown(all.stream().limit(MAX_HOMES).toList()), all.size() > MAX_HOMES);
    }

    @Override
    public List<HomePlaces.Point> points() {
        return shown(homes.findAll(Integer.MAX_VALUE)).stream().map(Shown::point)
                .map(each -> new HomePlaces.Point(each.latitude(), each.longitude())).toList();
    }

    private List<Shown> shown(List<HomePoint> all) {
        final Map<UUID, Set<Purpose>> given = consents.givenBy(all.stream().map(HomePoint::accountId).toList());
        final Map<UUID, CommunityMember> visible = profiles.visibleAmong(given.entrySet().stream()
                .filter(each -> each.getValue().contains(Purpose.COMMUNITY_NEARBY)).map(Map.Entry::getKey).toList());
        return all.stream().filter(each -> visible.containsKey(each.accountId()))
                .map(each -> new Shown(visible.get(each.accountId()), each.shown())).toList();
    }

    /** @param point the one that stands for the home, never the home */
    public record Shown(CommunityMember member, Place point) {
    }

    /** @param more there are others that do not fit */
    public record Watch(List<Shown> people, boolean more) {
    }
}
