package com.koinonia.events.persistence;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcChurchEventRepository implements ChurchEventRepository {
    private final JdbcClient jdbc;

    JdbcChurchEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ChurchEvent> findPublishedNotEnded(Instant now, Set<EventAudience> audiences, int limit) {
        return jdbc.sql("""
                        SELECT id, title, description, starts_at, ends_at, place, audience
                        FROM events.church_event
                        WHERE status = 'PUBLISHED' AND ends_at > :now AND audience IN (:audiences)
                        ORDER BY starts_at, id
                        LIMIT :limit
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("audiences", audiences.stream().map(Enum::name).toList())
                .param("limit", limit)
                .query(JdbcChurchEventRepository::toEvent)
                .list();
    }

    private static ChurchEvent toEvent(ResultSet row, int index) throws SQLException {
        return new ChurchEvent(
                row.getObject("id", UUID.class),
                row.getString("title"),
                row.getString("description"),
                row.getObject("starts_at", OffsetDateTime.class).toInstant(),
                row.getObject("ends_at", OffsetDateTime.class).toInstant(),
                row.getString("place"),
                EventAudience.valueOf(row.getString("audience")));
    }
}
