package com.koinonia.care.persistence;

import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareStatus;
import com.koinonia.care.model.Help;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCareRepository implements CareRepository {
    private static final String CASE = "SELECT id, account_id, record_id, help, status, responsible_id, talk_pending, "
            + "created_at, closed_at, version FROM care.care_case ";
    private static final String VISIT = "SELECT id, case_id, day, at, companions, status, created_at, version "
            + "FROM care.visit ";
    private static final String ID = "id";
    private static final String STATUS = "status";
    private static final String VERSION = "version";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcCareRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CareCase> find(UUID id) {
        return jdbc.sql(CASE + "WHERE id = :id").param(ID, id).query(JdbcCareRepository::readCase).optional();
    }

    @Override
    public Optional<CareCase> findForChange(UUID id) {
        return jdbc.sql(CASE + "WHERE id = :id FOR UPDATE").param(ID, id).query(JdbcCareRepository::readCase)
                .optional();
    }

    @Override
    public Optional<CareCase> findOpenOf(UUID accountId) {
        return jdbc.sql(CASE + "WHERE account_id = :account AND status <> 'CLOSED'").param(ACCOUNT, accountId)
                .query(JdbcCareRepository::readCase).optional();
    }

    @Override
    public List<CareCase> findAllOf(UUID accountId) {
        return jdbc.sql(CASE + "WHERE account_id = :account ORDER BY id FOR UPDATE").param(ACCOUNT, accountId)
                .query(JdbcCareRepository::readCase).list();
    }

    @Override
    public List<CareCase> findOpen() {
        return jdbc.sql(CASE + "WHERE status <> 'CLOSED' ORDER BY created_at, id")
                .query(JdbcCareRepository::readCase).list();
    }

    @Override
    public boolean add(CareCase care) {
        return with(jdbc.sql("""
                INSERT INTO care.care_case (id, account_id, record_id, help, status, responsible_id, talk_pending,
                                            created_at, closed_at, version)
                VALUES (:id, :account, :record, string_to_array(:help, ','), :status, :responsible, :talk, :created,
                        :closed, :version)
                ON CONFLICT DO NOTHING"""), care)
                .param(ACCOUNT, care.accountId(), Types.OTHER)
                .param("record", care.recordId(), Types.OTHER)
                .param("created", at(care.createdAt()))
                .update() == 1;
    }

    @Override
    public boolean update(CareCase care) {
        return with(jdbc.sql("""
                UPDATE care.care_case SET help = string_to_array(:help, ','), status = :status,
                    responsible_id = :responsible, talk_pending = :talk, closed_at = :closed, version = :version
                WHERE id = :id AND version = :version - 1"""), care).update() == 1;
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM care.care_case WHERE id = :id").param(ID, id).update();
    }

    @Override
    public int deleteClosedBefore(Instant when) {
        return jdbc.sql("DELETE FROM care.care_case WHERE status = 'CLOSED' AND closed_at < :when")
                .param("when", at(when)).update();
    }

    @Override
    public Optional<Outing> findVisit(UUID id) {
        return jdbc.sql(VISIT + "WHERE id = :id").param(ID, id).query(JdbcCareRepository::readVisit).optional();
    }

    @Override
    public List<Outing> findVisits(UUID caseId) {
        return jdbc.sql(VISIT + "WHERE case_id = :case ORDER BY created_at DESC, id").param("case", caseId)
                .query(JdbcCareRepository::readVisit).list();
    }

    @Override
    public List<Outing> findOpenVisits() {
        return jdbc.sql(VISIT + "WHERE status IN ('PROPOSED', 'ACCEPTED') ORDER BY day, id")
                .query(JdbcCareRepository::readVisit).list();
    }

    @Override
    public void addVisit(Outing visit) {
        jdbc.sql("""
                INSERT INTO care.visit (id, case_id, day, at, companions, status, created_at, version)
                VALUES (:id, :case, :day, :at, string_to_array(:companions, ',')::uuid[], :status, :created, :version)
                """)
                .param(ID, visit.id()).param("case", visit.caseId()).param("day", visit.day()).param("at", visit.at())
                .param("companions", visit.companions().stream().map(UUID::toString).collect(Collectors.joining(",")))
                .param(STATUS, visit.status().name()).param("created", at(visit.createdAt()))
                .param(VERSION, visit.version()).update();
    }

    @Override
    public boolean updateVisit(Outing visit) {
        return jdbc.sql("UPDATE care.visit SET status = :status, version = :version "
                        + "WHERE id = :id AND version = :version - 1")
                .param(STATUS, visit.status().name()).param(VERSION, visit.version()).param(ID, visit.id())
                .update() == 1;
    }

    @Override
    public void log(CareEvent event) {
        jdbc.sql("INSERT INTO care.care_event (case_id, visit_id, kind, done_by, about_id, done_at) "
                        + "VALUES (:case, :visit, :kind, :by, :about, :at)")
                .param("case", event.caseId()).param("visit", event.visitId(), Types.OTHER)
                .param("kind", event.kind().name()).param("by", event.by(), Types.OTHER)
                .param("about", event.aboutId(), Types.OTHER).param("at", at(event.when())).update();
    }

    private static StatementSpec with(StatementSpec sql, CareCase care) {
        return sql.param(ID, care.id())
                .param("help", care.help().stream().map(Enum::name).sorted().collect(Collectors.joining(",")))
                .param(STATUS, care.status().name())
                .param("responsible", care.responsibleId(), Types.OTHER)
                .param("talk", care.talkPending())
                .param("closed", at(care.closedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param(VERSION, care.version());
    }

    private static OffsetDateTime at(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static CareCase readCase(ResultSet row, int index) throws SQLException {
        final OffsetDateTime closed = row.getObject("closed_at", OffsetDateTime.class);
        return new CareCase(row.getObject(ID, UUID.class), row.getObject("account_id", UUID.class),
                row.getObject("record_id", UUID.class),
                Arrays.stream((String[]) row.getArray("help").getArray()).map(Help::valueOf)
                        .collect(Collectors.toSet()),
                CareStatus.valueOf(row.getString(STATUS)), row.getObject("responsible_id", UUID.class),
                row.getBoolean("talk_pending"), row.getObject("created_at", OffsetDateTime.class).toInstant(),
                closed == null ? null : closed.toInstant(), row.getInt(VERSION));
    }

    private static Outing readVisit(ResultSet row, int index) throws SQLException {
        return new Outing(row.getObject(ID, UUID.class), row.getObject("case_id", UUID.class),
                row.getObject("day", LocalDate.class), row.getObject("at", LocalTime.class),
                List.of((UUID[]) row.getArray("companions").getArray()), OutingStatus.valueOf(row.getString(STATUS)),
                row.getObject("created_at", OffsetDateTime.class).toInstant(), row.getInt(VERSION));
    }
}
