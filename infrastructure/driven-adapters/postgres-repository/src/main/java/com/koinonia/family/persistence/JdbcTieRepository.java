package com.koinonia.family.persistence;

import com.koinonia.family.model.Tie;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.TieStatus;
import com.koinonia.family.model.gateways.TieRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTieRepository implements TieRepository {
    private static final String SELECT = "SELECT id, from_id, to_id, kind, status, created_at, decided_at "
            + "FROM family.tie";
    private final JdbcClient jdbc;

    JdbcTieRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean add(Tie tie) {
        return jdbc.sql("""
                        INSERT INTO family.tie (id, from_id, to_id, kind, status, created_at)
                        VALUES (:id, :from, :to, :kind, :status, :at)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", tie.id())
                .param("from", tie.from())
                .param("to", tie.to())
                .param("kind", tie.kind().name())
                .param("status", tie.status().name())
                .param("at", tie.createdAt().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public boolean update(Tie tie, TieStatus expected) {
        return jdbc.sql("UPDATE family.tie SET status = :status, decided_at = :at "
                        + "WHERE id = :id AND status = :expected")
                .param("status", tie.status().name())
                .param("at", tie.decidedAt().atOffset(ZoneOffset.UTC))
                .param("id", tie.id())
                .param("expected", expected.name())
                .update() == 1;
    }

    @Override
    public Optional<Tie> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(JdbcTieRepository::toTie).optional();
    }

    @Override
    public List<Tie> findOpen(UUID person) {
        return jdbc.sql(SELECT + " WHERE (from_id = :person OR to_id = :person) AND status IN ('PENDING', 'CONFIRMED') "
                        + "ORDER BY created_at DESC, id")
                .param("person", person).query(JdbcTieRepository::toTie).list();
    }

    @Override
    public List<Tie> findBetween(UUID one, UUID other) {
        return jdbc.sql(SELECT + " WHERE (from_id = :one AND to_id = :other) OR (from_id = :other AND to_id = :one)")
                .param("one", one).param("other", other).query(JdbcTieRepository::toTie).list();
    }

    @Override
    public void deleteAll(UUID person) {
        jdbc.sql("DELETE FROM family.tie WHERE from_id = :person OR to_id = :person").param("person", person).update();
    }

    private static Tie toTie(ResultSet row, int index) throws SQLException {
        final OffsetDateTime decided = row.getObject("decided_at", OffsetDateTime.class);
        return new Tie(row.getObject("id", UUID.class), row.getObject("from_id", UUID.class),
                row.getObject("to_id", UUID.class), TieKind.valueOf(row.getString("kind")),
                TieStatus.valueOf(row.getString("status")),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                decided == null ? null : decided.toInstant());
    }
}
