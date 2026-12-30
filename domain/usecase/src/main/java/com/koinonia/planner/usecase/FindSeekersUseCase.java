package com.koinonia.planner.usecase;

import com.koinonia.groups.HomePlanning;
import com.koinonia.groups.NearSeekers;
import com.koinonia.planner.model.PlannerSettings;
import com.koinonia.planner.model.Spot;
import com.koinonia.planner.model.Streets;
import com.koinonia.planner.model.gateways.PlannerSettingsRepository;
import com.koinonia.territory.CityPlaces;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/** Who waits and would reach a home, with what each one needs. */
public class FindSeekersUseCase implements NearSeekers {
    private final HomePlanning planning;
    private final CityPlaces places;
    private final PlannerSettingsRepository settings;
    private final Streets streets;

    public FindSeekersUseCase(HomePlanning planning, CityPlaces places, PlannerSettingsRepository settings,
                              Streets streets) {
        this.planning = planning;
        this.places = places;
        this.settings = settings;
        this.streets = streets;
    }

    @Override
    public Set<UUID> of(UUID hostId, boolean stepFree) {
        final Map<UUID, HomePlanning.Needs> waiting = planning.seekers();
        final Set<UUID> everyone = new HashSet<>(waiting.keySet());
        everyone.add(hostId);
        final Map<UUID, Spot> spots = PlanGroupsUseCase.spots(places, everyone);
        final Spot home = spots.get(hostId);
        if (home == null) {
            return Set.of();
        }
        final PlannerSettings limits = settings.find();
        final ToDoubleFunction<Spot> way = streets.to(home, limits.reach());
        return waiting.entrySet().stream().filter(each -> !each.getKey().equals(hostId))
                .filter(each -> spots.containsKey(each.getKey()))
                .filter(each -> stepFree || !each.getValue().stepFree())
                .filter(each -> way.applyAsDouble(spots.get(each.getKey()))
                        <= (each.getValue().near() ? limits.nearReach() : limits.reach()))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
    }
}
