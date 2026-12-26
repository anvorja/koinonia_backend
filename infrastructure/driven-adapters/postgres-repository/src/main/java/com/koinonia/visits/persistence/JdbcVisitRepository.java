package com.koinonia.visits.persistence;

import com.koinonia.visits.model.Visit;
import com.koinonia.visits.model.VisitEvent;
import com.koinonia.visits.model.VisitStatus;
import com.koinonia.visits.model.gateways.VisitRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcVisitRepository implements VisitRepository {
    private static final String SELECT =
            "SELECT id, account_id, record_id, visitor_id, status, created_at, version FROM visits.visit ";
    private static final String OPEN = "status IN ('REQUESTED', 'ASSIGNED') ";

    private final JdbcClient jdbc;

    JdbcVisitRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Visit> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(JdbcVisitRepository::read).optional();
    }

    @Override
    public List<Visit> findOpen() {
        return jdbc.sql(SELECT + "WHERE " + OPEN + "ORDER BY created_at").query(JdbcVisitRepository::read).list();
    }

    @Override
    public Optional<Visit> findOpenOf(UUID accountId, UUID recordId) {
        return jdbc.sql(SELECT + "WHERE " + OPEN + "AND (account_id = :account OR record_id = :record) LIMIT 1")
                .param("account", accountId, Types.OTHER).param("record", recordId, Types.OTHER)
                .query(JdbcVisitRepository::read).optional();
    }

    @Override
    public List<Visit> findOpenFor(UUID visitorId) {
        return jdbc.sql(SELECT + "WHERE status = 'ASSIGNED' AND visitor_id = :visitor ORDER BY created_at")
                .param("visitor", visitorId).query(JdbcVisitRepository::read).list();
    }

    @Override
    public boolean add(Visit visit) {
        return jdbc.sql("""
                        INSERT INTO visits.visit (id, account_id, record_id, status, created_at, version)
                        VALUES (:id, :account, :record, :status, :at, :version) ON CONFLICT DO NOTHING
                        """)
                .param("id", visit.id())
                .param("account", visit.accountId(), Types.OTHER)
                .param("record", visit.recordId(), Types.OTHER)
                .param("status", visit.status().name())
                .param("at", visit.createdAt().atOffset(ZoneOffset.UTC))
                .param("version", visit.version())
                .update() == 1;
    }

    @Override
    public boolean update(Visit visit) {
        return jdbc.sql("UPDATE visits.visit SET visitor_id = :visitor, status = :status, version = :version "
                        + "WHERE id = :id AND version = :version - 1")
                .param("visitor", visit.visitorId(), Types.OTHER)
                .param("status", visit.status().name())
                .param("version", visit.version())
                .param("id", visit.id())
                .update() == 1;
    }

    @Override
    public void log(VisitEvent event) {
        jdbc.sql("INSERT INTO visits.visit_event (visit_id, kind, done_by, visitor_id, done_at) "
                        + "VALUES (:visit, :kind, :by, :visitor, :at)")
                .param("visit", event.visitId())
                .param("kind", event.kind().name())
                .param("by", event.by())
                .param("visitor", event.visitorId(), Types.OTHER)
                .param("at", event.when().atOffset(ZoneOffset.UTC))
                .update();
    }

    private static Visit read(ResultSet row, int index) throws SQLException {
        return new Visit(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getObject("record_id", UUID.class), row.getObject("visitor_id", UUID.class),
                VisitStatus.valueOf(row.getString("status")),
                row.getObject("created_at", OffsetDateTime.class).toInstant(), row.getInt("version"));
    }
}
