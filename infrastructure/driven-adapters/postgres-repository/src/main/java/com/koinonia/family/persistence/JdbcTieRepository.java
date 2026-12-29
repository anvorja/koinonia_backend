package com.koinonia.family.persistence;

import com.koinonia.family.model.Tie;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.TieStatus;
import com.koinonia.family.model.gateways.TieRepository;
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
class JdbcTieRepository implements TieRepository {
    private static final String SELECT = "SELECT id, from_id, to_id, kind, status, created_at, decided_at, "
            + "confirmed_at, correction_kind, correction_by FROM family.tie";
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
    public boolean update(Tie tie, Tie before) {
        final Tie.Correction next = tie.correction();
        final Tie.Correction seen = before.correction();
        return jdbc.sql("""
                        UPDATE family.tie SET kind = :kind, status = :status, decided_at = :at,
                            confirmed_at = :confirmed, correction_kind = :nextKind, correction_by = :nextBy
                        WHERE id = :id AND status = :expected AND kind = :seen
                            AND correction_kind IS NOT DISTINCT FROM :seenKind
                            AND correction_by IS NOT DISTINCT FROM :seenBy
                        """)
                .param("kind", tie.kind().name())
                .param("status", tie.status().name())
                .param("at", tie.decidedAt().atOffset(ZoneOffset.UTC))
                .param("confirmed", tie.confirmedAt() == null ? null : tie.confirmedAt().atOffset(ZoneOffset.UTC),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .param("nextKind", next == null ? null : next.kind().name(), Types.VARCHAR)
                .param("nextBy", next == null ? null : next.by(), Types.OTHER)
                .param("id", tie.id())
                .param("expected", before.status().name())
                .param("seen", before.kind().name())
                .param("seenKind", seen == null ? null : seen.kind().name(), Types.VARCHAR)
                .param("seenBy", seen == null ? null : seen.by(), Types.OTHER)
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
    public List<Tie> findEnded(UUID person) {
        return jdbc.sql(SELECT + " WHERE (from_id = :person OR to_id = :person) AND status = 'ENDED' "
                        + "ORDER BY decided_at DESC, id")
                .param("person", person).query(JdbcTieRepository::toTie).list();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM family.tie WHERE id = :id AND status = 'ENDED'").param("id", id).update();
    }

    @Override
    public int deleteOld(Instant endedBefore, Instant refusedBefore) {
        return jdbc.sql("DELETE FROM family.tie WHERE status = 'ENDED' AND decided_at < :ended "
                        + "OR status IN ('REJECTED', 'WITHDRAWN') AND decided_at < :refused")
                .param("ended", endedBefore.atOffset(ZoneOffset.UTC))
                .param("refused", refusedBefore.atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void deleteAll(UUID person) {
        jdbc.sql("DELETE FROM family.tie WHERE from_id = :person OR to_id = :person").param("person", person).update();
    }

    private static Tie toTie(ResultSet row, int index) throws SQLException {
        final String correction = row.getString("correction_kind");
        return new Tie(row.getObject("id", UUID.class), row.getObject("from_id", UUID.class),
                row.getObject("to_id", UUID.class), TieKind.valueOf(row.getString("kind")),
                TieStatus.valueOf(row.getString("status")),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                instant(row, "decided_at"), instant(row, "confirmed_at"), correction == null ? null
                : new Tie.Correction(TieKind.valueOf(correction), row.getObject("correction_by", UUID.class)));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        final OffsetDateTime at = row.getObject(column, OffsetDateTime.class);
        return at == null ? null : at.toInstant();
    }
}
