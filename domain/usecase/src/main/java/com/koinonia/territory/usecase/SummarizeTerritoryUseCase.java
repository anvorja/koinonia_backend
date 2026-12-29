package com.koinonia.territory.usecase;

import com.koinonia.access.Sectors;
import com.koinonia.groups.GroupDemand;
import com.koinonia.territory.model.Area;
import com.koinonia.territory.model.Coverage;
import com.koinonia.territory.model.Headcount;
import com.koinonia.territory.model.gateways.CoverageSettings;
import com.koinonia.territory.model.gateways.SectorAreaRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Where groups are missing. It only counts: nobody can ask it for a person, and it opens nothing by itself. */
public class SummarizeTerritoryUseCase {
    private final Sectors sectors;
    private final SectorAreaRepository drawn;
    private final LocatePeopleUseCase locate;
    private final GroupDemand demand;
    private final CoverageSettings settings;
    private final Clock clock;

    public SummarizeTerritoryUseCase(Sectors sectors, SectorAreaRepository drawn, LocatePeopleUseCase locate,
                                     GroupDemand demand, CoverageSettings settings, Clock clock) {
        this.sectors = sectors;
        this.drawn = drawn;
        this.locate = locate;
        this.demand = demand;
        this.settings = settings;
        this.clock = clock;
    }

    /** Who coordinates a sector only gets its areas, and nothing about the rest. */
    public Summary summary(String subject) {
        final Sectors.Viewer viewer = sectors.viewer(subject);
        final Counted city = count();
        final Set<String> allowed = viewer.wholeCity() ? null : areasOf(viewer.sectors().keySet());
        final List<Coverage> found = locate.areas().stream()
                .filter(area -> allowed == null || allowed.contains(area.code()))
                .map(area -> city.coverage(area, settings.needed()))
                .filter(each -> each.groups() > 0 || !Integer.valueOf(0).equals(each.interested().number()))
                .sorted(Comparator.comparing(Coverage::state)
                        .thenComparing(SummarizeTerritoryUseCase::known, Comparator.reverseOrder())).toList();
        final List<Integer> counts = new ArrayList<>(found.stream()
                .map(each -> city.interested.getOrDefault(each.area().code(), 0)).toList());
        final Missing missing = viewer.wholeCity() ? new Missing(Headcount.of(city.unknown),
                Headcount.of(city.outside), city.unplaced) : null;
        if (missing != null) {
            counts.add(city.unknown);
            counts.add(city.outside);
        }
        return new Summary(clock.instant(), settings.needed(), viewer.wholeCity(),
                viewer.sectors().values().stream().sorted().toList(), allowed == null ? null : allowed.size(),
                Headcount.total(counts), found, missing);
    }

    private static int known(Coverage coverage) {
        return Optional.ofNullable(coverage.interested().number()).orElse(0);
    }

    private Set<String> areasOf(Collection<UUID> own) {
        final Set<String> codes = new HashSet<>();
        final Map<UUID, List<String>> current = drawn.current();
        own.forEach(each -> codes.addAll(current.getOrDefault(each, List.of())));
        return codes;
    }

    private Counted count() {
        final Counted counted = new Counted();
        for (final LocatePeopleUseCase.Spot spot : locate.locate(demand.interested()).values()) {
            switch (spot.known()) {
                case AREA -> counted.interested.merge(spot.area().code(), 1, Integer::sum);
                case OUTSIDE -> counted.outside++;
                default -> counted.unknown++;
            }
        }
        for (final GroupDemand.Open group : demand.open()) {
            locate.map().named(group.zone()).ifPresentOrElse(area -> {
                counted.groups.merge(area.code(), 1, Integer::sum);
                counted.free.merge(area.code(), group.free(), Integer::sum);
            }, () -> counted.unplaced.add(group.name()));
        }
        counted.unplaced.sort(String.CASE_INSENSITIVE_ORDER);
        return counted;
    }

    /** By code of the area. The exact numbers never leave this class when they are small. */
    private static final class Counted {
        private final Map<String, Integer> interested = new HashMap<>();
        private final Map<String, Integer> groups = new HashMap<>();
        private final Map<String, Integer> free = new HashMap<>();
        private final List<String> unplaced = new ArrayList<>();
        private int outside;
        private int unknown;

        private Coverage coverage(Area area, int needed) {
            return Coverage.of(area, interested.getOrDefault(area.code(), 0), groups.getOrDefault(area.code(), 0),
                    free.getOrDefault(area.code(), 0),
                    area.near().stream().mapToInt(each -> free.getOrDefault(each, 0)).sum(), needed);
        }
    }

    /**
     * @param sectors    those that the reader coordinates
     * @param ownAreas   how many areas those sectors have; {@code null} for who sees the whole city
     * @param interested in the areas of the reader
     * @param areas      those with someone waiting or with a group. First where one is missing
     * @param missing    {@code null} unless the reader sees the whole city
     */
    public record Summary(Instant at, int needed, boolean wholeCity, List<String> sectors, Integer ownAreas,
                          Headcount interested, List<Coverage> areas, Missing missing) {
    }

    /**
     * What the numbers of the areas leave out.
     *
     * @param unknown  interested people whose area is not known
     * @param outside  interested people of other towns
     * @param unplaced names of the open groups whose area is not in the map
     */
    public record Missing(Headcount unknown, Headcount outside, List<String> unplaced) {
    }
}
