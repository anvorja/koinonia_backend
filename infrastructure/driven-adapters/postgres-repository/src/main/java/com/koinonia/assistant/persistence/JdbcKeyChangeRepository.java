package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.gateways.KeyChangeRepository;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcKeyChangeRepository implements KeyChangeRepository {
    private final JdbcClient jdbc;

    JdbcKeyChangeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<AssistantModel, KeyChange> latest() {
        final Map<AssistantModel, KeyChange> latest = new EnumMap<>(AssistantModel.class);
        jdbc.sql("SELECT DISTINCT ON (model) model, ending, done_at FROM assistant.key_change ORDER BY model, id DESC")
                .query(row -> {
                    if (row.getString("ending") != null) {
                        latest.put(AssistantModel.valueOf(row.getString("model")),
                                new KeyChange(row.getString("ending"), row.getTimestamp("done_at").toInstant()));
                    }
                });
        return latest;
    }

    @Override
    public void add(AssistantModel model, String ending, UUID by, Instant at) {
        jdbc.sql("INSERT INTO assistant.key_change (model, ending, done_by, done_at) "
                        + "VALUES (:model, :ending, :by, :at)")
                .param("model", model.name()).param("ending", ending).param("by", by).param("at", Rows.at(at))
                .update();
    }
}
