package com.koinonia.territory.usecase;

import com.koinonia.access.Sectors;
import com.koinonia.groups.GroupDemand;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.nearby.ShownHomes;
import com.koinonia.territory.model.Area;
import com.koinonia.territory.model.Headcount;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * How the community is spread over the city: who chose to appear on the map, next to the groups of each comuna. It only
 * counts, with the same points that the community sees.
 */
public class CountByComunaUseCase {
    private static final String COUNTRYSIDE = "";

    private final Sectors sectors;
    private final ShownHomes homes;
    private final LocatePeopleUseCase locate;
    private final GroupDemand demand;
    private final Clock clock;

    public CountByComunaUseCase(Sectors sectors, ShownHomes homes, LocatePeopleUseCase locate, GroupDemand demand,
                                Clock clock) {
        this.sectors = sectors;
        this.homes = homes;
        this.locate = locate;
        this.demand = demand;
        this.clock = clock;
    }

    public Distribution count(String subject) {
        sectors.checkDistributionViewer(subject);
        final Map<String, Tally> found = new TreeMap<>();
        int outside = 0;
        for (final HomePlaces.Point point : homes.points()) {
            final Optional<Area> area = locate.map().at(point.latitude(), point.longitude());
            if (area.isPresent()) {
                tally(found, area.get()).people++;
            } else {
                outside++;
            }
        }
        for (final GroupDemand.Open group : demand.open()) {
            locate.map().named(group.zone()).ifPresent(area -> {
                final Tally tally = tally(found, area);
                tally.groups++;
                tally.free += group.free();
            });
        }
        final List<Integer> counts = new ArrayList<>(found.values().stream().map(each -> each.people).toList());
        counts.add(outside);
        // Those with a hidden number keep the order of the comunas: any other one would tell which has more.
        final List<Comuna> comunas = found.entrySet().stream().map(CountByComunaUseCase::toComuna)
                .sorted(Comparator.comparing(CountByComunaUseCase::known, Comparator.reverseOrder())).toList();
        return new Distribution(clock.instant(), Headcount.total(counts), comunas, Headcount.of(outside));
    }

    private static Tally tally(Map<String, Tally> found, Area area) {
        return found.computeIfAbsent(area.comuna() == null ? COUNTRYSIDE : area.comuna(), code -> new Tally());
    }

    private static Comuna toComuna(Map.Entry<String, Tally> each) {
        return new Comuna(COUNTRYSIDE.equals(each.getKey()) ? null : each.getKey(),
                Headcount.of(each.getValue().people), each.getValue().groups, each.getValue().free);
    }

    /** A hidden number goes after the known ones and before zero. */
    private static int known(Comuna comuna) {
        return Optional.ofNullable(comuna.people().number()).orElse(1);
    }

    private static final class Tally {
        private int people;
        private int groups;
        private int free;
    }

    /**
     * @param total   {@code null} number when, by subtraction, it would give a hidden one
     * @param comunas those with someone or with a group; first where there are more people
     * @param outside of other towns
     */
    public record Distribution(Instant at, Headcount total, List<Comuna> comunas, Headcount outside) {
    }

    /**
     * @param code   {@code null} for the countryside
     * @param groups open ones
     * @param free   places left in them
     */
    public record Comuna(String code, Headcount people, int groups, int free) {
    }
}
