package com.koinonia.care.persistence;

import com.koinonia.care.model.Incident;
import com.koinonia.care.model.gateways.IncidentRepository;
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
class JdbcIncidentRepository implements IncidentRepository {
    private static final String SELECT = "SELECT id, case_id, person_id, record_id, reported_by, about_id, body, "
            + "created_at, reviewed_by, outcome, reviewed_at FROM care.incident ";

    private final JdbcClient jdbc;

    JdbcIncidentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Incident incident) {
        jdbc.sql("""
                INSERT INTO care.incident (id, case_id, person_id, record_id, reported_by, about_id, body, created_at)
                VALUES (:id, :case, :person, :record, :by, :about, :body, :at)""")
                .param("id", incident.id()).param("case", incident.caseId())
                .param("person", incident.personId(), Types.OTHER).param("record", incident.recordId(), Types.OTHER)
                .param("by", incident.reportedBy()).param("about", incident.aboutId(), Types.OTHER)
                .param("body", incident.text()).param("at", at(incident.createdAt())).update();
    }

    @Override
    public Optional<Incident> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(JdbcIncidentRepository::read).optional();
    }

    @Override
    public List<Incident> findAll() {
        return jdbc.sql(SELECT + "ORDER BY (reviewed_at IS NOT NULL), created_at DESC, id")
                .query(JdbcIncidentRepository::read).list();
    }

    @Override
    public boolean isPendingAbout(UUID accountId) {
        return jdbc.sql("SELECT EXISTS (SELECT FROM care.incident WHERE about_id = :account AND reviewed_at IS NULL)")
                .param("account", accountId).query(Boolean.class).single();
    }

    @Override
    public boolean review(Incident incident) {
        return jdbc.sql("UPDATE care.incident SET reviewed_by = :by, outcome = :outcome, reviewed_at = :at "
                        + "WHERE id = :id AND reviewed_at IS NULL")
                .param("by", incident.reviewedBy()).param("outcome", incident.outcome())
                .param("at", at(incident.reviewedAt())).param("id", incident.id()).update() == 1;
    }

    @Override
    public int deleteBefore(Instant when) {
        return jdbc.sql("DELETE FROM care.incident WHERE created_at < :when").param("when", at(when)).update();
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Incident read(ResultSet row, int index) throws SQLException {
        final OffsetDateTime reviewed = row.getObject("reviewed_at", OffsetDateTime.class);
        return new Incident(row.getObject("id", UUID.class), row.getObject("case_id", UUID.class),
                row.getObject("person_id", UUID.class), row.getObject("record_id", UUID.class),
                row.getObject("reported_by", UUID.class), row.getObject("about_id", UUID.class),
                row.getString("body"), row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getObject("reviewed_by", UUID.class), row.getString("outcome"),
                reviewed == null ? null : reviewed.toInstant());
    }
}
