package com.koinonia.territory.api;

import com.koinonia.territory.model.Area;
import com.koinonia.territory.model.CityMap;
import com.koinonia.territory.model.Coverage;
import com.koinonia.territory.model.Headcount;
import com.koinonia.territory.usecase.CountByComunaUseCase;
import com.koinonia.territory.usecase.DrawSectorsUseCase;
import com.koinonia.territory.usecase.LocatePeopleUseCase;
import com.koinonia.territory.usecase.SummarizeTerritoryUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The areas of the city, and how many people wait for a group in each one. Never who they are. */
@RestController
@RequestMapping("/api/v1")
class TerritoryController {
    private final LocatePeopleUseCase locatePeople;
    private final SummarizeTerritoryUseCase summarizeTerritory;
    private final DrawSectorsUseCase drawSectors;
    private final CountByComunaUseCase countByComuna;

    TerritoryController(LocatePeopleUseCase locatePeople, SummarizeTerritoryUseCase summarizeTerritory,
                        DrawSectorsUseCase drawSectors, CountByComunaUseCase countByComuna) {
        this.locatePeople = locatePeople;
        this.summarizeTerritory = summarizeTerritory;
        this.drawSectors = drawSectors;
        this.countByComuna = countByComuna;
    }

    @GetMapping("/areas")
    AreasResponse areas() {
        return new AreasResponse(CityMap.SOURCE, locatePeople.areas().stream().map(AreaResponse::of).toList());
    }

    /** Where the caller is counted. */
    @GetMapping("/me/area")
    OwnAreaResponse own(Principal principal) {
        final LocatePeopleUseCase.Spot spot = locatePeople.own(principal.getName());
        return new OwnAreaResponse(spot.known(), spot.area() == null ? null : spot.area().label());
    }

    @GetMapping("/admin/territorial-summary")
    SummaryResponse summary(Principal principal) {
        return SummaryResponse.of(summarizeTerritory.summary(principal.getName()));
    }

    @GetMapping("/admin/community-by-comuna")
    DistributionResponse distribution(Principal principal) {
        return DistributionResponse.of(countByComuna.count(principal.getName()));
    }

    @GetMapping("/admin/sectors")
    List<DrawSectorsUseCase.Sector> sectors(Principal principal) {
        return drawSectors.all(principal.getName());
    }

    @PutMapping("/admin/sectors/{id}/areas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void draw(Principal principal, @PathVariable UUID id, @RequestBody AreasBody body) {
        drawSectors.draw(principal.getName(), id, body.areas());
    }

    /**
     * Each number of people is {@code null} when it is small, or when it would give a small one away.
     *
     * @param minimum with fewer people the number is hidden
     */
    record DistributionResponse(Instant at, String source, int minimum, Integer total, List<ComunaResponse> comunas,
                                Integer outside) {
        static DistributionResponse of(CountByComunaUseCase.Distribution found) {
            return new DistributionResponse(found.at(), CityMap.SOURCE, Headcount.SHOWN_FROM, found.total().number(),
                    found.comunas().stream().map(ComunaResponse::of).toList(), found.outside().number());
        }
    }

    /** @param code {@code null} for the countryside */
    record ComunaResponse(String code, Integer people, int groups, int free) {
        static ComunaResponse of(CountByComunaUseCase.Comuna each) {
            return new ComunaResponse(each.code(), each.people().number(), each.groups(), each.free());
        }
    }

    record AreasBody(List<String> areas) {
    }

    record AreasResponse(String source, List<AreaResponse> areas) {
    }

    record AreaResponse(String code, String name, Area.Kind kind, String comuna) {
        static AreaResponse of(Area area) {
            return new AreaResponse(area.code(), area.label(), area.kind(), area.comuna());
        }
    }

    record OwnAreaResponse(LocatePeopleUseCase.Known known, String name) {
    }

    /**
     * Each number of people is {@code null} when it is small.
     *
     * @param ownAreas   how many areas the reader looks after; {@code null} for the whole city
     * @param unknown    interested people whose area is not known; {@code null} also for who only sees a sector
     * @param unplaced   open groups whose area is not in the map; {@code null} for who only sees a sector
     */
    record SummaryResponse(Instant at, String source, int needed, boolean wholeCity, List<String> sectors,
                           Integer ownAreas, Integer interested, List<CoverageResponse> areas, Integer unknown,
                           Integer outside, List<String> unplaced) {
        static SummaryResponse of(SummarizeTerritoryUseCase.Summary found) {
            final SummarizeTerritoryUseCase.Missing missing = found.missing();
            return new SummaryResponse(found.at(), CityMap.SOURCE, found.needed(), found.wholeCity(),
                    found.sectors(), found.ownAreas(), found.interested().number(),
                    found.areas().stream().map(CoverageResponse::of).toList(),
                    missing == null ? null : missing.unknown().number(),
                    missing == null ? null : missing.outside().number(),
                    missing == null ? null : missing.unplaced());
        }
    }

    record CoverageResponse(String code, String name, String comuna, Integer interested, int groups, int free,
                            int near, Coverage.State state) {
        static CoverageResponse of(Coverage each) {
            return new CoverageResponse(each.area().code(), each.area().label(), each.area().comuna(),
                    each.interested().number(), each.groups(), each.free(), each.near(), each.state());
        }
    }
}
