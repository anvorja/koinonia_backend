package com.koinonia.family.persistence;

import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorEvent;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.gateways.MinorRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcMinorRepository implements MinorRepository {
    private static final String SELECT = "SELECT id, representative_id, kind, legal_name, birth_date, status, "
            + "record_id, policy_version, answer, version, created_at FROM family.minor";
    private final JdbcClient jdbc;

    JdbcMinorRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Minor minor) {
        jdbc.sql("""
                        INSERT INTO family.minor (id, representative_id, kind, legal_name, birth_date, status,
                                                  policy_version, version, created_at)
                        VALUES (:id, :representative, :kind, :name, :birth, :status, :policy, :version, :at)
                        """)
                .param("id", minor.id())
                .param("representative", minor.representative())
                .param("kind", minor.kind().name())
                .param("name", minor.legalName())
                .param("birth", minor.birthDate())
                .param("status", minor.status().name())
                .param("policy", minor.policy())
                .param("version", minor.version())
                .param("at", minor.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public boolean update(Minor minor) {
        return jdbc.sql("""
                        UPDATE family.minor
                        SET legal_name = :name, birth_date = :birth, status = :status, record_id = :record,
                            answer = :answer, version = :version
                        WHERE id = :id AND version = :version - 1
                        """)
                .param("name", minor.legalName(), Types.VARCHAR)
                .param("birth", minor.birthDate(), Types.DATE)
                .param("status", minor.status().name())
                .param("record", minor.recordId(), Types.OTHER)
                .param("answer", minor.answer(), Types.VARCHAR)
                .param("version", minor.version())
                .param("id", minor.id())
                .update() == 1;
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM family.minor WHERE id = :id").param("id", id).update();
    }

    @Override
    public Optional<Minor> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(JdbcMinorRepository::toMinor).optional();
    }

    @Override
    public List<Minor> findByRepresentative(UUID accountId) {
        return jdbc.sql(SELECT + " WHERE representative_id = :account ORDER BY created_at, id")
                .param("account", accountId).query(JdbcMinorRepository::toMinor).list();
    }

    @Override
    public List<Minor> findAll(int limit) {
        return jdbc.sql(SELECT + " ORDER BY status = 'OPEN' DESC, created_at, id LIMIT :limit").param("limit", limit)
                .query(JdbcMinorRepository::toMinor).list();
    }

    @Override
    public void record(MinorEvent event) {
        jdbc.sql("""
                        INSERT INTO family.minor_event (minor_id, representative_id, action, policy_version, note,
                                                        actor_id, at)
                        VALUES (:minor, :representative, :action, :policy, :note, :actor, :at)
                        """)
                .param("minor", event.minorId())
                .param("representative", event.representative())
                .param("action", event.action().name())
                .param("policy", event.policy(), Types.INTEGER)
                .param("note", event.note(), Types.VARCHAR)
                .param("actor", event.actor())
                .param("at", event.at().atOffset(ZoneOffset.UTC))
                .update();
    }

    private static Minor toMinor(ResultSet row, int index) throws SQLException {
        return new Minor(row.getObject("id", UUID.class), row.getObject("representative_id", UUID.class),
                TieKind.valueOf(row.getString("kind")), row.getString("legal_name"),
                row.getObject("birth_date", LocalDate.class), MinorStatus.valueOf(row.getString("status")),
                row.getObject("record_id", UUID.class), row.getInt("policy_version"), row.getString("answer"),
                row.getInt("version"), row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
