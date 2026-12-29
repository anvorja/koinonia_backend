package com.koinonia.territory.usecase;

import com.koinonia.access.Sectors;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.territory.model.CityMap;
import com.koinonia.territory.model.SectorChange;
import com.koinonia.territory.model.TerritoryException;
import com.koinonia.territory.model.gateways.SectorAreaRepository;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Which areas each sector has. It decides what its coordinator sees, so every change stays written. */
public class DrawSectorsUseCase {
    private final Sectors sectors;
    private final SectorAreaRepository drawn;
    private final LocatePeopleUseCase locate;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public DrawSectorsUseCase(Sectors sectors, SectorAreaRepository drawn, LocatePeopleUseCase locate,
                              UnitOfWork unitOfWork, Clock clock) {
        this.sectors = sectors;
        this.drawn = drawn;
        this.locate = locate;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Sector> all(String subject) {
        sectors.organizer(subject);
        final Map<UUID, List<String>> current = drawn.current();
        return sectors.all().entrySet().stream()
                .map(each -> new Sector(each.getKey(), each.getValue(),
                        current.getOrDefault(each.getKey(), List.of())))
                .sorted(Comparator.comparing(Sector::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** The same area may be in two sectors: two people can look after it. */
    public void draw(String subject, UUID sectorId, List<String> areas) {
        final UUID caller = sectors.organizer(subject).id();
        if (!sectors.all().containsKey(sectorId)) {
            throw TerritoryException.sectorNotFound();
        }
        final List<String> codes = areas == null ? List.of()
                : areas.stream().filter(each -> each != null).distinct().sorted().toList();
        if (codes.stream().anyMatch(each -> locate.map().find(each).isEmpty())) {
            throw TerritoryException.unknownArea();
        }
        unitOfWork.run(() -> {
            drawn.add(new SectorChange(sectorId, codes, CityMap.VERSION, caller, clock.instant()));
            return sectorId;
        });
    }

    public record Sector(UUID id, String name, List<String> areas) {
    }
}
