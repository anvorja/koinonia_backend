package com.koinonia.people.persistence;

import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.ImportJob.Outcome;
import com.koinonia.people.model.ImportJob.RowResult;
import com.koinonia.people.model.ImportJob.Status;
import com.koinonia.people.model.ImportJob.Totals;
import com.koinonia.people.model.ImportRow;
import com.koinonia.people.model.gateways.ImportRepository;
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
class JdbcImportRepository implements ImportRepository {
    private static final String SELECT = "SELECT * FROM people.import_job ";
    private static final String JOB = "job";

    private final JdbcClient jdbc;

    JdbcImportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(ImportJob job, List<ImportRow> rows) {
        jdbc.sql("""
                        INSERT INTO people.import_job (id, file_name, content_hash, ignored_columns, status,
                                                       created_by, created_at)
                        VALUES (:job, :name, :hash, :ignored, :status, :by, :at)
                        """)
                .param(JOB, job.id()).param("name", job.fileName()).param("hash", job.contentHash())
                .param("ignored", job.ignoredColumns().toArray(String[]::new)).param("status", job.status().name())
                .param("by", job.createdBy()).param("at", utc(job.createdAt())).update();
        for (final ImportRow row : rows) {
            final String columns = row.isUsable() ? ", " + FactColumns.NAMES : "";
            final String values = row.isUsable() ? ", " + FactColumns.VALUES : "";
            final JdbcClient.StatementSpec insert = jdbc.sql("INSERT INTO people.import_row (job_id, row_number, "
                            + "source_code, label, problems" + columns + ") VALUES (:job, :number, :code, :label, "
                            + ":problems" + values + ")")
                    .param(JOB, job.id()).param("number", row.number())
                    .param("code", row.sourceCode(), Types.VARCHAR).param("label", row.label(), Types.VARCHAR)
                    .param("problems", row.problems().toArray(String[]::new));
            (row.isUsable() ? FactColumns.bind(insert, row.facts()) : insert).update();
        }
    }

    @Override
    public Optional<ImportJob> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :job").param(JOB, id).query(JdbcImportRepository::toJob).optional();
    }

    @Override
    public Optional<ImportJob> lock(UUID id) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('people.import'))").query().singleRow();
        return jdbc.sql(SELECT + "WHERE id = :job FOR UPDATE").param(JOB, id).query(JdbcImportRepository::toJob)
                .optional();
    }

    @Override
    public List<ImportRow> rows(UUID id) {
        return jdbc.sql("SELECT * FROM people.import_row WHERE job_id = :job ORDER BY row_number").param(JOB, id)
                .query((row, index) -> new ImportRow(row.getInt("row_number"), row.getString("source_code"),
                        row.getString("label"), row.getString("legal_name") == null ? null : FactColumns.read(row),
                        texts(row, "problems")))
                .list();
    }

    @Override
    public List<RowResult> results(UUID id) {
        return jdbc.sql("SELECT * FROM people.import_result WHERE job_id = :job ORDER BY row_number").param(JOB, id)
                .query((row, index) -> new RowResult(row.getInt("row_number"), row.getString("source_code"),
                        Outcome.valueOf(row.getString("outcome")), row.getObject("record_id", UUID.class),
                        texts(row, "problems")))
                .list();
    }

    @Override
    public void finish(ImportJob job, UUID finishedBy, List<RowResult> results) {
        final Totals totals = job.totals();
        jdbc.sql("""
                        UPDATE people.import_job SET status = :status, finished_by = :by, finished_at = :at,
                               created_count = :created, updated_count = :updated, skipped_count = :skipped,
                               rejected_count = :rejected
                        WHERE id = :job
                        """)
                .param(JOB, job.id()).param("status", job.status().name()).param("by", finishedBy)
                .param("at", utc(job.finishedAt()))
                .param("created", totals == null ? null : totals.created(), Types.INTEGER)
                .param("updated", totals == null ? null : totals.updated(), Types.INTEGER)
                .param("skipped", totals == null ? null : totals.skipped(), Types.INTEGER)
                .param("rejected", totals == null ? null : totals.rejected(), Types.INTEGER).update();
        jdbc.sql("DELETE FROM people.import_row WHERE job_id = :job").param(JOB, job.id()).update();
        for (final RowResult result : results) {
            jdbc.sql("INSERT INTO people.import_result (job_id, row_number, source_code, outcome, record_id, "
                            + "problems) VALUES (:job, :number, :code, :outcome, :record, :problems)")
                    .param(JOB, job.id()).param("number", result.number())
                    .param("code", result.sourceCode(), Types.VARCHAR).param("outcome", result.outcome().name())
                    .param("record", result.recordId(), Types.OTHER)
                    .param("problems", result.problems().toArray(String[]::new)).update();
        }
    }

    @Override
    public void expire(Instant createdBefore, Instant now) {
        jdbc.sql("""
                        WITH expired AS (
                            UPDATE people.import_job SET status = 'DISCARDED', finished_at = :now
                            WHERE status = 'PENDING' AND created_at <= :before RETURNING id)
                        DELETE FROM people.import_row WHERE job_id IN (SELECT id FROM expired)
                        """)
                .param("now", utc(now)).param("before", utc(createdBefore)).update();
    }

    @Override
    public List<ImportJob> findLatest(int limit) {
        return jdbc.sql(SELECT + "ORDER BY created_at DESC, id LIMIT :limit").param("limit", limit)
                .query(JdbcImportRepository::toJob).list();
    }

    private static ImportJob toJob(ResultSet row, int index) throws SQLException {
        final OffsetDateTime finishedAt = row.getObject("finished_at", OffsetDateTime.class);
        return new ImportJob(row.getObject("id", UUID.class), row.getString("file_name"),
                row.getString("content_hash"), texts(row, "ignored_columns"),
                Status.valueOf(row.getString("status")), row.getObject("created_by", UUID.class),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                finishedAt == null ? null : finishedAt.toInstant(),
                row.getObject("created_count") == null ? null : new Totals(row.getInt("created_count"),
                        row.getInt("updated_count"), row.getInt("skipped_count"), row.getInt("rejected_count")));
    }

    private static List<String> texts(ResultSet row, String column) throws SQLException {
        return List.of((String[]) row.getArray(column).getArray());
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }
}
