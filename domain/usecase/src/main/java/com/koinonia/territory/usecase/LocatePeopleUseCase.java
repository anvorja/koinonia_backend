package com.koinonia.territory.usecase;

import com.koinonia.access.People;
import com.koinonia.groups.HomeAreas;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.people.Neighborhoods;
import com.koinonia.territory.CityPlaces;
import com.koinonia.territory.model.Area;
import com.koinonia.territory.model.CityMap;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** In which area each person lives: where they marked their home, or else the neighbourhood that they wrote. */
public class LocatePeopleUseCase implements HomeAreas, CityPlaces {
    private final CityMap map = CityMap.load();
    private final People people;
    private final HomePlaces homes;
    private final Neighborhoods neighborhoods;

    public LocatePeopleUseCase(People people, HomePlaces homes, Neighborhoods neighborhoods) {
        this.people = people;
        this.homes = homes;
        this.neighborhoods = neighborhoods;
    }

    /** To choose one instead of writing it. */
    public List<Area> areas() {
        return map.areas();
    }

    /** Only for that same person. */
    public Spot own(String subject) {
        final UUID caller = people.caller(subject).id();
        return locate(List.of(caller)).get(caller);
    }

    @Override
    public Map<UUID, String> named(Collection<UUID> accounts) {
        return locate(accounts).entrySet().stream().filter(each -> each.getValue().area() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, each -> each.getValue().area().label()));
    }

    @Override
    public Map<UUID, HomePlaces.Point> of(Collection<UUID> accounts) {
        final Map<UUID, HomePlaces.Point> found = new HashMap<>(homes.of(accounts));
        neighborhoods.of(accounts).forEach((account, written) -> map.named(written).map(map::middle)
                .ifPresent(at -> found.putIfAbsent(account, new HomePlaces.Point(at[0], at[1]))));
        return found;
    }

    @Override
    public Optional<String> nameAt(double latitude, double longitude) {
        return map.at(latitude, longitude).map(Area::label);
    }

    @Override
    public Optional<String> named(String written) {
        return map.named(written).map(Area::label);
    }

    CityMap map() {
        return map;
    }

    Map<UUID, Spot> locate(Collection<UUID> accounts) {
        final Map<UUID, HomePlaces.Point> marked = homes.of(accounts);
        final Map<UUID, String> written = neighborhoods.of(accounts);
        return accounts.stream().collect(Collectors.toMap(Function.identity(),
                each -> spot(marked.get(each), written.get(each))));
    }

    private Spot spot(HomePlaces.Point home, String written) {
        if (home != null) {
            return map.at(home.latitude(), home.longitude()).map(area -> new Spot(Known.AREA, area))
                    .orElseGet(() -> new Spot(Known.OUTSIDE, null));
        }
        final Optional<Area> named = map.named(written);
        return named.map(area -> new Spot(Known.AREA, area))
                .orElseGet(() -> new Spot(CityMap.isOutside(written) ? Known.OUTSIDE : Known.NO, null));
    }

    public enum Known {
        AREA,
        OUTSIDE,
        NO
    }

    /** @param area {@code null} unless it is known */
    public record Spot(Known known, Area area) {
    }
}
