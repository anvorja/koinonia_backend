package com.koinonia.people.persistence;

import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcOfficialRecordRepository implements OfficialRecordRepository {
    private final JdbcClient jdbc;

    JdbcOfficialRecordRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<OfficialRecord> findByAccount(UUID accountId) {
        return jdbc.sql("""
                        SELECT id, account_id, legal_name, birth_date, membership, attending_since, member_since,
                               baptized_on, version
                        FROM people.official_record WHERE account_id = :account
                        """)
                .param("account", accountId).query(JdbcOfficialRecordRepository::toRecord).optional();
    }

    @Override
    public List<RecordChange> history(UUID recordId) {
        return jdbc.sql("""
                        SELECT r.id, r.account_id, c.legal_name, c.birth_date, c.membership, c.attending_since,
                               c.member_since, c.baptized_on, c.version, c.note, c.changed_by, c.changed_at
                        FROM people.official_record_change c JOIN people.official_record r ON r.id = c.record_id
                        WHERE c.record_id = :record ORDER BY c.version DESC
                        """)
                .param("record", recordId)
                .query((row, index) -> new RecordChange(toRecord(row, index), row.getString("note"),
                        row.getObject("changed_by", UUID.class),
                        row.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public boolean save(RecordChange change, int expectedVersion) {
        final int saved = with(change, jdbc.sql(expectedVersion == 0 ? """
                INSERT INTO people.official_record (id, account_id, legal_name, birth_date, membership,
                    attending_since, member_since, baptized_on, version, updated_at)
                VALUES (:id, :account, :legalName, :birthDate, :membership, :attendingSince, :memberSince,
                    :baptizedOn, :version, :at)
                ON CONFLICT DO NOTHING
                """ : """
                UPDATE people.official_record SET legal_name = :legalName, birth_date = :birthDate,
                    membership = :membership, attending_since = :attendingSince, member_since = :memberSince,
                    baptized_on = :baptizedOn, version = :version, updated_at = :at
                WHERE id = :id AND account_id = :account AND version = :expected
                """)).param("account", change.result().accountId()).param("expected", expectedVersion).update();
        if (saved == 0) {
            return false;
        }
        with(change, jdbc.sql("""
                INSERT INTO people.official_record_change (record_id, version, legal_name, birth_date, membership,
                    attending_since, member_since, baptized_on, note, changed_by, changed_at)
                VALUES (:id, :version, :legalName, :birthDate, :membership, :attendingSince, :memberSince,
                    :baptizedOn, :note, :by, :at)
                """)).param("note", change.note()).param("by", change.changedBy()).update();
        return true;
    }

    @Override
    public void registerAccess(UUID accountId, UUID readBy, Instant when) {
        jdbc.sql("INSERT INTO people.record_access (account_id, read_by, read_at) VALUES (:account, :by, :at)")
                .param("account", accountId).param("by", readBy).param("at", when.atOffset(ZoneOffset.UTC))
                .update();
    }

    private static JdbcClient.StatementSpec with(RecordChange change, JdbcClient.StatementSpec statement) {
        final OfficialRecord result = change.result();
        return statement.param("id", result.id())
                .param("legalName", result.legalName())
                .param("birthDate", result.birthDate(), Types.DATE)
                .param("membership", result.membership().name())
                .param("attendingSince", result.attendingSince(), Types.DATE)
                .param("memberSince", result.memberSince(), Types.DATE)
                .param("baptizedOn", result.baptizedOn(), Types.DATE)
                .param("version", result.version())
                .param("at", change.changedAt().atOffset(ZoneOffset.UTC));
    }

    private static OfficialRecord toRecord(ResultSet row, int index) throws SQLException {
        return new OfficialRecord(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getString("legal_name"), row.getObject("birth_date", LocalDate.class),
                Membership.valueOf(row.getString("membership")), row.getObject("attending_since", LocalDate.class),
                row.getObject("member_since", LocalDate.class), row.getObject("baptized_on", LocalDate.class),
                row.getInt("version"));
    }
}
