package com.koinonia.talents.persistence;

import com.koinonia.talents.model.Connection;
import com.koinonia.talents.model.ConnectionStatus;
import com.koinonia.talents.model.gateways.ConnectionRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcConnectionRepository implements ConnectionRepository {
    private static final String SELECT = "SELECT id, from_id, to_id, talent, message, from_phone, to_phone, status, "
            + "answer, created_at, closed_at, from_done, to_done FROM talents.connection";
    private final JdbcClient jdbc;

    JdbcConnectionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean add(Connection connection) {
        return jdbc.sql("""
                        INSERT INTO talents.connection (id, from_id, to_id, talent, message, from_phone, to_phone,
                                                        status, created_at)
                        VALUES (:id, :from, :to, :talent, :message, :fromPhone, :toPhone, :status, :at)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", connection.id())
                .param("from", connection.from())
                .param("to", connection.to())
                .param("talent", connection.talent())
                .param("message", connection.message())
                .param("fromPhone", connection.fromPhone())
                .param("toPhone", connection.toPhone())
                .param("status", connection.status().name())
                .param("at", utc(connection.createdAt()))
                .update() == 1;
    }

    @Override
    public boolean update(Connection connection, ConnectionStatus expected) {
        return jdbc.sql("""
                        UPDATE talents.connection
                        SET status = :status, answer = :answer, from_phone = :fromPhone, to_phone = :toPhone,
                            closed_at = :closed
                        WHERE id = :id AND status = :expected
                        """)
                .param("status", connection.status().name())
                .param("answer", connection.answer(), Types.VARCHAR)
                .param("fromPhone", connection.fromPhone())
                .param("toPhone", connection.toPhone())
                .param("closed", utc(connection.closedAt()))
                .param("id", connection.id())
                .param("expected", expected.name())
                .update() == 1;
    }

    @Override
    public void saveResult(Connection connection, UUID person) {
        final boolean from = person.equals(connection.from());
        jdbc.sql("UPDATE talents.connection SET " + (from ? "from_done" : "to_done") + " = :done WHERE id = :id")
                .param("done", from ? connection.fromDone() : connection.toDone(), Types.BOOLEAN)
                .param("id", connection.id())
                .update();
    }

    @Override
    public Optional<Connection> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(JdbcConnectionRepository::toConnection)
                .optional();
    }

    @Override
    public List<Connection> findByPerson(UUID accountId, int limit) {
        return jdbc.sql(SELECT + " WHERE from_id = :person OR to_id = :person ORDER BY created_at DESC, id "
                        + "LIMIT :limit")
                .param("person", accountId).param("limit", limit).query(JdbcConnectionRepository::toConnection)
                .list();
    }

    @Override
    public List<Connection> findBetween(UUID one, UUID other) {
        return jdbc.sql(SELECT + " WHERE (from_id = :one AND to_id = :other) OR (from_id = :other AND to_id = :one)")
                .param("one", one).param("other", other).query(JdbcConnectionRepository::toConnection).list();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM talents.connection WHERE from_id = :person OR to_id = :person")
                .param("person", accountId).update();
    }

    private static Connection toConnection(ResultSet row, int index) throws SQLException {
        final OffsetDateTime closed = row.getObject("closed_at", OffsetDateTime.class);
        return new Connection(row.getObject("id", UUID.class), row.getObject("from_id", UUID.class),
                row.getObject("to_id", UUID.class), row.getString("talent"), row.getString("message"),
                row.getBoolean("from_phone"), row.getBoolean("to_phone"),
                ConnectionStatus.valueOf(row.getString("status")), row.getString("answer"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                closed == null ? null : closed.toInstant(), row.getObject("from_done", Boolean.class),
                row.getObject("to_done", Boolean.class));
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
