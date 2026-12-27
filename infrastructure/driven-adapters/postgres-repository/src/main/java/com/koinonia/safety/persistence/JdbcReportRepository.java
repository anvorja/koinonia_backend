package com.koinonia.safety.persistence;

import com.koinonia.safety.model.Avoid;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportCategory;
import com.koinonia.safety.model.ReportEvent;
import com.koinonia.safety.model.ReportOutcome;
import com.koinonia.safety.model.ReportStatus;
import com.koinonia.safety.model.gateways.ReportRepository;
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
class JdbcReportRepository implements ReportRepository {
    private static final String SELECT = "SELECT id, reporter_id, category, description, person, account_id, talent, "
            + "avoid, status, responsible, outcome, answer, created_at, version FROM safety.report";
    private final JdbcClient jdbc;

    JdbcReportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Report report) {
        jdbc.sql("""
                        INSERT INTO safety.report (id, reporter_id, category, description, person, account_id, talent,
                                                   avoid, status, created_at, version)
                        VALUES (:id, :reporter, :category, :description, :person, :account, :talent, :avoid, :status,
                                :at, :version)
                        """)
                .param("id", report.id())
                .param("reporter", report.reporterId())
                .param("category", report.category().name())
                .param("description", report.description())
                .param("person", report.person(), Types.VARCHAR)
                .param("account", report.accountId(), Types.OTHER)
                .param("talent", report.talent(), Types.VARCHAR)
                .param("avoid", report.avoid().name())
                .param("status", report.status().name())
                .param("at", utc(report.createdAt()))
                .param("version", report.version())
                .update();
    }

    @Override
    public Optional<Report> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(JdbcReportRepository::toReport).optional();
    }

    @Override
    public List<Report> findByReporter(UUID reporterId, int limit) {
        return jdbc.sql(SELECT + " WHERE reporter_id = :reporter ORDER BY created_at DESC, id LIMIT :limit")
                .param("reporter", reporterId).param("limit", limit).query(JdbcReportRepository::toReport).list();
    }

    @Override
    public List<Report> findByClosed(boolean closed, int limit) {
        return jdbc.sql(SELECT + (closed ? " WHERE status = 'CLOSED' ORDER BY created_at DESC, id LIMIT :limit"
                        : " WHERE status <> 'CLOSED' ORDER BY created_at, id LIMIT :limit"))
                .param("limit", limit).query(JdbcReportRepository::toReport).list();
    }

    @Override
    public boolean update(Report report) {
        return jdbc.sql("""
                        UPDATE safety.report
                        SET account_id = :account, status = :status, responsible = :responsible, outcome = :outcome,
                            answer = :answer, version = :version
                        WHERE id = :id AND version = :version - 1
                        """)
                .param("account", report.accountId(), Types.OTHER)
                .param("status", report.status().name())
                .param("responsible", report.responsible(), Types.OTHER)
                .param("outcome", report.outcome() == null ? null : report.outcome().name(), Types.VARCHAR)
                .param("answer", report.answer(), Types.VARCHAR)
                .param("version", report.version())
                .param("id", report.id())
                .update() == 1;
    }

    @Override
    public void record(ReportEvent event) {
        jdbc.sql("""
                        INSERT INTO safety.report_event (report_id, kind, note, actor_id, at)
                        VALUES (:report, :kind, :note, :actor, :at)
                        """)
                .param("report", event.reportId())
                .param("kind", event.kind().name())
                .param("note", event.note(), Types.VARCHAR)
                .param("actor", event.actorId())
                .param("at", utc(event.at()))
                .update();
    }

    @Override
    public List<ReportEvent> findEvents(UUID reportId) {
        return jdbc.sql("SELECT report_id, kind, note, actor_id, at FROM safety.report_event "
                        + "WHERE report_id = :report ORDER BY id")
                .param("report", reportId)
                .query((row, index) -> new ReportEvent(row.getObject("report_id", UUID.class),
                        ReportEvent.Kind.valueOf(row.getString("kind")), row.getString("note"),
                        row.getObject("actor_id", UUID.class), instant(row, "at")))
                .list();
    }

    @Override
    public void recordRead(UUID reportId, UUID readBy, Instant at) {
        jdbc.sql("INSERT INTO safety.report_access (report_id, read_by, read_at) VALUES (:report, :by, :at)")
                .param("report", reportId).param("by", readBy).param("at", utc(at)).update();
    }

    private static Report toReport(ResultSet row, int index) throws SQLException {
        final String outcome = row.getString("outcome");
        return new Report(row.getObject("id", UUID.class), row.getObject("reporter_id", UUID.class),
                ReportCategory.valueOf(row.getString("category")), row.getString("description"),
                row.getString("person"), row.getObject("account_id", UUID.class),
                row.getString("talent"), Avoid.valueOf(row.getString("avoid")),
                ReportStatus.valueOf(row.getString("status")),
                row.getObject("responsible", UUID.class), outcome == null ? null : ReportOutcome.valueOf(outcome),
                row.getString("answer"), instant(row, "created_at"), row.getInt("version"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
