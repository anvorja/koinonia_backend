package com.koinonia.territory.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Sectors;
import com.koinonia.groups.GroupDemand;
import com.koinonia.nearby.HomePlaces;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.territory.model.Coverage;
import com.koinonia.territory.model.SectorChange;
import com.koinonia.territory.model.TerritoryException;
import com.koinonia.territory.model.gateways.SectorAreaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class TerritoryUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T15:00:00Z"), ZoneOffset.UTC);
    private static final UUID NORTH = UUID.randomUUID();
    private static final UUID SOUTH = UUID.randomUUID();
    private static final HomePlaces.Point SAN_ANTONIO = new HomePlaces.Point(3.4475, -76.5405);
    private static final HomePlaces.Point MELENDEZ = new HomePlaces.Point(3.3745, -76.5445);
    private static final HomePlaces.Point JAMUNDI = new HomePlaces.Point(3.2612, -76.5389);

    private final Map<UUID, HomePlaces.Point> homes = new HashMap<>();
    private final Map<UUID, String> written = new HashMap<>();
    private final Set<UUID> interested = new HashSet<>();
    private final List<GroupDemand.Open> open = new ArrayList<>();
    private final Drawn drawn = new Drawn();
    private final Church church = new Church();
    private final LocatePeopleUseCase locate = new LocatePeopleUseCase(church, ids -> homes, ids -> written);
    private final GroupDemand demand = new GroupDemand() {
        @Override
        public List<Open> open() {
            return open;
        }

        @Override
        public Set<UUID> interested() {
            return interested;
        }
    };
    private final List<HomePlaces.Point> shown = new ArrayList<>();
    private final CountByComunaUseCase byComuna =
            new CountByComunaUseCase(church, () -> shown, locate, demand, CLOCK);
    private final SummarizeTerritoryUseCase summarize = new SummarizeTerritoryUseCase(church, drawn, locate,
            demand, () -> 15, CLOCK);
    private final DrawSectorsUseCase draw = new DrawSectorsUseCase(church, drawn, locate, DIRECT, CLOCK);

    @Test
    void theMarkedHomeCountsMoreThanTheWrittenNeighbourhood() {
        final UUID caller = church.caller("ana").id();
        assertThat(locate.own("ana").known()).isEqualTo(LocatePeopleUseCase.Known.NO);
        written.put(caller, "Jamundí");
        assertThat(locate.own("ana").known()).isEqualTo(LocatePeopleUseCase.Known.OUTSIDE);
        written.put(caller, "ciudad jardín");
        assertThat(locate.own("ana").area().name()).isEqualTo("Urbanización Ciudad Jardín");
        homes.put(caller, SAN_ANTONIO);
        assertThat(locate.own("ana").area().name()).isEqualTo("San Antonio");
        homes.put(caller, JAMUNDI);
        assertThat(locate.own("ana").known()).isEqualTo(LocatePeopleUseCase.Known.OUTSIDE);
        assertThat(locate.areas()).hasSize(357);
    }

    @Test
    void anAreaWithFifteenPeopleAndNoPlacesComesFirst() {
        people(6, "Ciudad Jardín");
        people(15, "San Antonio");
        people(3, "Meléndez");
        people(5, null);
        open.add(new GroupDemand.Open(UUID.randomUUID(), "Casa azul", "ciudad jardin", 4));
        open.add(new GroupDemand.Open(UUID.randomUUID(), "Sin mapa", "cerca al parque", 9));
        final SummarizeTerritoryUseCase.Summary city = summarize.summary("pastor");
        assertThat(city.areas()).extracting(each -> each.area().name())
                .containsExactly("San Antonio", "Urbanización Ciudad Jardín", "Meléndez");
        assertThat(city.areas()).extracting(Coverage::state).containsExactly(Coverage.State.NEEDS_GROUP,
                Coverage.State.FEW, Coverage.State.FEW);
        assertThat(city.areas().get(1).free()).isEqualTo(4);
        assertThat(city.areas().getLast().interested().number()).isNull();
        // With the total, the three of Meléndez would be known.
        assertThat(city.interested().number()).isNull();
        assertThat(city.missing().unknown().number()).isEqualTo(5);
        assertThat(city.missing().outside().number()).isZero();
        assertThat(city.missing().unplaced()).containsExactly("Sin mapa");
        assertThat(city.at()).isEqualTo(CLOCK.instant());
    }

    @Test
    void placesInTheNextAreaAreEnough() {
        people(15, "San Antonio");
        final String near = locate.map().find(locate.map().named("San Antonio").orElseThrow().near().iterator().next())
                .orElseThrow().label();
        open.add(new GroupDemand.Open(UUID.randomUUID(), "Vecino", near, 15));
        final Coverage found = summarize.summary("pastor").areas().stream()
                .filter(each -> "San Antonio".equals(each.area().name())).findFirst().orElseThrow();
        assertThat(found.state()).isEqualTo(Coverage.State.COVERED);
        assertThat(found.near()).isEqualTo(15);
    }

    @Test
    void whoCoordinatesASectorSeesNothingOfAnother() {
        people(20, "San Antonio");
        people(20, "Ciudad Jardín");
        final String antonio = locate.map().named("San Antonio").orElseThrow().code();
        final String jardin = locate.map().named("Ciudad Jardín").orElseThrow().code();
        assertThat(summarize.summary("coordinator").areas()).isEmpty();
        assertThat(summarize.summary("coordinator").ownAreas()).isZero();
        draw.draw("pastor", SOUTH, List.of(jardin));
        assertThat(summarize.summary("coordinator").areas()).isEmpty();
        draw.draw("pastor", NORTH, List.of(antonio, antonio));
        final SummarizeTerritoryUseCase.Summary own = summarize.summary("coordinator");
        assertThat(own.areas()).extracting(each -> each.area().code()).containsExactly(antonio);
        assertThat(own.interested().number()).isEqualTo(20);
        assertThat(own.missing()).isNull();
        assertThat(own.sectors()).containsExactly("Norte");
        assertThat(own.ownAreas()).isEqualTo(1);
        assertThat(draw.all("pastor")).extracting(DrawSectorsUseCase.Sector::name).containsExactly("Norte", "Sur");
        draw.draw("pastor", NORTH, null);
        assertThat(summarize.summary("coordinator").areas()).isEmpty();
        assertThat(drawn.changes).hasSize(3);
    }

    @Test
    void onlyRealAreasGoInRealSectors() {
        assertThatThrownBy(() -> draw.draw("pastor", UUID.randomUUID(), List.of()))
                .isInstanceOf(TerritoryException.class).hasMessageContaining("sector");
        assertThatThrownBy(() -> draw.draw("pastor", NORTH, List.of("nada")))
                .isInstanceOf(TerritoryException.class).hasMessageContaining("mapa");
        assertThat(drawn.changes).isEmpty();
    }

    @Test
    void theCommunityIsCountedByComunaWithoutSmallNumbers() {
        shown.addAll(Collections.nCopies(6, SAN_ANTONIO));
        shown.addAll(Collections.nCopies(5, JAMUNDI));
        open.add(new GroupDemand.Open(UUID.randomUUID(), "Casa azul", "ciudad jardin", 4));
        open.add(new GroupDemand.Open(UUID.randomUUID(), "Sin mapa", "cerca al parque", 9));
        final CountByComunaUseCase.Distribution all = byComuna.count("admin");
        assertThat(all.total().number()).isEqualTo(11);
        assertThat(all.outside().number()).isEqualTo(5);
        assertThat(all.comunas()).extracting(CountByComunaUseCase.Comuna::code).containsExactly("03", "22");
        assertThat(all.comunas()).extracting(each -> each.people().number()).containsExactly(6, 0);
        assertThat(all.comunas().getLast().groups()).isOne();
        assertThat(all.comunas().getLast().free()).isEqualTo(4);
        assertThat(all.at()).isEqualTo(CLOCK.instant());
        shown.add(MELENDEZ);
        final CountByComunaUseCase.Distribution few = byComuna.count("admin");
        // With the total, the only one of that comuna would be known.
        assertThat(few.total().number()).isNull();
        assertThat(few.comunas()).extracting(each -> each.people().number()).containsExactly(6, null, 0);
        assertThatThrownBy(() -> byComuna.count("pastor")).isInstanceOf(TerritoryException.class);
    }

    private void people(int many, String neighborhood) {
        for (int i = 0; i < many; i++) {
            final UUID id = UUID.randomUUID();
            interested.add(id);
            if (neighborhood != null) {
                written.put(id, neighborhood);
            }
        }
    }

    private static final class Drawn implements SectorAreaRepository {
        private final List<SectorChange> changes = new ArrayList<>();

        @Override
        public Map<UUID, List<String>> current() {
            final Map<UUID, List<String>> found = new HashMap<>();
            changes.forEach(each -> found.put(each.sectorId(), each.areas()));
            return found;
        }

        @Override
        public void add(SectorChange change) {
            changes.add(change);
        }
    }

    private static final class Church implements Sectors, People {
        private final Identity someone = new Identity(UUID.randomUUID(), "Ana", "ABCD1234");

        @Override
        public Viewer viewer(String subject) {
            return "pastor".equals(subject) ? new Viewer(someone.id(), true, Map.of())
                    : new Viewer(someone.id(), false, Map.of(NORTH, "Norte"));
        }

        @Override
        public Identity organizer(String subject) {
            return someone;
        }

        @Override
        public void checkDistributionViewer(String subject) {
            if (!"admin".equals(subject)) {
                throw TerritoryException.unknownArea();
            }
        }

        @Override
        public Map<UUID, String> all() {
            return Map.of(NORTH, "Norte", SOUTH, "Sur");
        }

        @Override
        public Identity caller(String subject) {
            return someone;
        }

        @Override
        public Identity recordKeeper(String subject) {
            return someone;
        }

        @Override
        public List<Identity> findAll(Collection<UUID> accountIds) {
            return List.of(someone);
        }

        @Override
        public boolean isInCommunity(UUID accountId) {
            return true;
        }
    }
}
