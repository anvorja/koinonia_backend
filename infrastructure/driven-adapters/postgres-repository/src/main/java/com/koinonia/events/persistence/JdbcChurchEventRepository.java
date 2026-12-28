package com.koinonia.events.persistence;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcChurchEventRepository implements ChurchEventRepository {
    private static final String SELECT = """
            SELECT id, title, description, starts_at, ends_at, place, audience, status, sign_up,
                   capacity, version
            FROM events.church_event
            """;
    private static final String VERSION = "version";
    private static final String LIMIT = "limit";

    private final JdbcClient jdbc;

    JdbcChurchEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ChurchEvent> findNotEnded(Instant now, Set<EventAudience> audiences, Set<EventStatus> statuses,
                                          int limit) {
        return jdbc.sql(SELECT + """
                        WHERE status IN (:statuses) AND ends_at > :now AND audience IN (:audiences)
                        ORDER BY starts_at, id
                        LIMIT :limit
                        """)
                .param("now", utc(now))
                .param("statuses", statuses.stream().map(Enum::name).toList())
                .param("audiences", audiences.stream().map(Enum::name).toList())
                .param(LIMIT, limit)
                .query(JdbcChurchEventRepository::toEvent)
                .list();
    }

    @Override
    public List<ChurchEvent> findManaged(Instant now, int limit) {
        return jdbc.sql(SELECT + """
                        WHERE ends_at > :now OR status = 'DRAFT'
                            OR EXISTS (SELECT FROM events.sign_up WHERE event_id = church_event.id)
                        ORDER BY starts_at, id
                        LIMIT :limit
                        """)
                .param("now", utc(now)).param(LIMIT, limit)
                .query(JdbcChurchEventRepository::toEvent).list();
    }

    @Override
    public Optional<ChurchEvent> findById(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id)
                .query(JdbcChurchEventRepository::toEvent).optional();
    }

    @Override
    public Optional<ChurchEvent> findForChange(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id FOR UPDATE").param("id", id)
                .query(JdbcChurchEventRepository::toEvent).optional();
    }

    @Override
    public boolean save(ChurchEvent event, UUID changedBy, Instant when) {
        final int saved = with(event, when, jdbc.sql(event.version() == 1 ? """
                INSERT INTO events.church_event
                    (id, title, description, starts_at, ends_at, place, audience, status, sign_up,
                     capacity, version, updated_at)
                VALUES (:id, :title, :description, :starts, :ends, :place, :audience, :status, :signUp, :capacity,
                        :version, :when)
                """ : """
                UPDATE events.church_event
                SET title = :title, description = :description, starts_at = :starts, ends_at = :ends, place = :place,
                    audience = :audience, status = :status, sign_up = :signUp, capacity = :capacity,
                    version = :version, updated_at = :when
                WHERE id = :id AND version = :version - 1
                """)).update();
        if (saved == 1) {
            with(event, when, jdbc.sql("""
                    INSERT INTO events.event_change
                        (event_id, version, title, description, starts_at, ends_at, place, audience, status, sign_up,
                         capacity, changed_by, changed_at)
                    VALUES (:id, :version, :title, :description, :starts, :ends, :place, :audience, :status, :signUp,
                            :capacity, :by, :when)
                    """)).param("by", changedBy).update();
        }
        return saved == 1;
    }

    @Override
    public boolean deleteDraft(UUID id, int version) {
        return jdbc.sql("DELETE FROM events.church_event WHERE id = :id AND version = :version AND status = 'DRAFT'")
                .param("id", id).param(VERSION, version).update() == 1;
    }

    private static JdbcClient.StatementSpec with(ChurchEvent event, Instant when, JdbcClient.StatementSpec statement) {
        final EventDetails details = event.details();
        return statement.param("id", event.id()).param("title", details.title())
                .param("description", details.description()).param("starts", utc(event.startsAt()))
                .param("ends", utc(event.endsAt())).param("place", details.place())
                .param("audience", details.audience().name()).param("status", event.status().name())
                .param("signUp", details.signUp()).param("capacity", details.capacity(), Types.INTEGER)
                .param(VERSION, event.version()).param("when", utc(when));
    }

    private static ChurchEvent toEvent(ResultSet row, int index) throws SQLException {
        return new ChurchEvent(row.getObject("id", UUID.class),
                new EventDetails(row.getString("title"), row.getString("description"), row.getString("place"),
                        local(row, "starts_at"), local(row, "ends_at"),
                        EventAudience.valueOf(row.getString("audience")), row.getBoolean("sign_up"),
                        row.getObject("capacity", Integer.class)),
                EventStatus.valueOf(row.getString("status")), row.getInt(VERSION));
    }

    private static LocalDateTime local(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).atZoneSameInstant(EventDetails.CHURCH_ZONE)
                .toLocalDateTime();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }
}
