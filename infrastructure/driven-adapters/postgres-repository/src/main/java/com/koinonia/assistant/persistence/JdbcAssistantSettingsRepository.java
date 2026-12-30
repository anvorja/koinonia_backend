package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.AssistantSettings;
import com.koinonia.assistant.model.gateways.AssistantSettingsRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAssistantSettingsRepository implements AssistantSettingsRepository {
    private static final String ALL = "SELECT open, model, dollars, testing, version FROM assistant.settings";

    private final JdbcClient jdbc;

    JdbcAssistantSettingsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public AssistantSettings find() {
        return jdbc.sql(ALL).query(JdbcAssistantSettingsRepository::settings).single();
    }

    @Override
    public AssistantSettings findForChange() {
        return jdbc.sql(ALL + " FOR UPDATE").query(JdbcAssistantSettingsRepository::settings).single();
    }

    @Override
    public void save(AssistantSettings settings, UUID by, Instant at) {
        jdbc.sql("UPDATE assistant.settings SET open = :open, model = :model, dollars = :dollars, testing = :testing, "
                        + "version = :version")
                .param("open", settings.open()).param("model", settings.model().name())
                .param("dollars", settings.dollars()).param("testing", settings.testing())
                .param("version", settings.version()).update();
        jdbc.sql("""
                INSERT INTO assistant.settings_change (version, open, model, dollars, testing, done_by, done_at)
                VALUES (:version, :open, :model, :dollars, :testing, :by, :at)""")
                .param("open", settings.open()).param("model", settings.model().name())
                .param("dollars", settings.dollars()).param("testing", settings.testing())
                .param("version", settings.version())
                .param("by", by).param("at", Rows.at(at)).update();
    }

    private static AssistantSettings settings(ResultSet row, int number) throws SQLException {
        return new AssistantSettings(row.getBoolean("open"), AssistantModel.valueOf(row.getString("model")),
                row.getInt("dollars"), row.getBoolean("testing"), row.getInt("version"));
    }
}
