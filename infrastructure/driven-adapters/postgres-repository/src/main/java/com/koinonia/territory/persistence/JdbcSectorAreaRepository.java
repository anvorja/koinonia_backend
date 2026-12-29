package com.koinonia.territory.persistence;

import com.koinonia.territory.model.SectorChange;
import com.koinonia.territory.model.gateways.SectorAreaRepository;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSectorAreaRepository implements SectorAreaRepository {
    private final JdbcClient jdbc;

    JdbcSectorAreaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<UUID, List<String>> current() {
        final Map<UUID, List<String>> found = new HashMap<>();
        jdbc.sql("SELECT DISTINCT ON (sector_id) sector_id, areas FROM territory.sector_change "
                + "ORDER BY sector_id, id DESC").query(row -> {
                    found.put(row.getObject("sector_id", UUID.class),
                            List.of((String[]) row.getArray("areas").getArray()));
                });
        return found;
    }

    @Override
    public void add(SectorChange change) {
        jdbc.sql("""
                        INSERT INTO territory.sector_change (sector_id, areas, map_version, done_by, done_at)
                        VALUES (:sector, string_to_array(:areas, ','), :map, :by, :at)
                        """)
                .param("sector", change.sectorId()).param("areas", String.join(",", change.areas()))
                .param("map", change.mapVersion()).param("by", change.doneBy())
                .param("at", change.doneAt().atOffset(ZoneOffset.UTC)).update();
    }
}
