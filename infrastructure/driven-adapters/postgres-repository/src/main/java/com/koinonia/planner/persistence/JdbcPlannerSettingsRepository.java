package com.koinonia.planner.persistence;

import com.koinonia.planner.model.PlannerSettings;
import com.koinonia.planner.model.gateways.PlannerSettingsRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPlannerSettingsRepository implements PlannerSettingsRepository {
    private final JdbcClient jdbc;

    JdbcPlannerSettingsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PlannerSettings find() {
        return jdbc.sql("SELECT * FROM planner.settings").query((row, index) -> new PlannerSettings(
                row.getInt("reach"), row.getInt("near_reach"), row.getInt("least"), row.getInt("ideal"),
                row.getInt("most"), row.getInt("rest"), row.getInt("version"))).single();
    }

    @Override
    public boolean update(PlannerSettings settings, UUID by, Instant when) {
        return jdbc.sql("""
                UPDATE planner.settings SET reach = :reach, near_reach = :near, least = :least, ideal = :ideal,
                    most = :most, rest = :rest, version = :version, changed_by = :by, changed_at = :at
                WHERE version = :version - 1""").param("reach", settings.reach())
                .param("near", settings.nearReach()).param("least", settings.least())
                .param("ideal", settings.ideal()).param("most", settings.most()).param("rest", settings.rest())
                .param("version", settings.version()).param("by", by).param("at", when.atOffset(ZoneOffset.UTC))
                .update() == 1;
    }
}
