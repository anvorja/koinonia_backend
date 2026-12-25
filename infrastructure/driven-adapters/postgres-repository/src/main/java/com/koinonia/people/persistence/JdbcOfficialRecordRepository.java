package com.koinonia.people.persistence;

import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcOfficialRecordRepository implements OfficialRecordRepository {
    private static final Logger log = LoggerFactory.getLogger(JdbcOfficialRecordRepository.class);
    private static final String SELECT = "SELECT id, account_id, source_code, reviewed_at, version, "
            + FactColumns.NAMES + " FROM people.official_record ";
    private static final String BY_NAME = "WHERE strpos(search_name, people.fold(:name)) > 0 ";
    private static final String RECORD = "record";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcOfficialRecordRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<OfficialRecord> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(JdbcOfficialRecordRepository::toRecord).optional();
    }

    @Override
    public Optional<OfficialRecord> findById(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :record").param(RECORD, id)
                .query(JdbcOfficialRecordRepository::toRecord).optional();
    }

    @Override
    public List<OfficialRecord> findCandidates(Collection<String> sourceCodes, Collection<RecordFacts> facts) {
        return jdbc.sql(SELECT + """
                        WHERE source_code = ANY (:codes) OR email = ANY (:emails)
                           OR birth_date = ANY (:birthDates::date[])
                           OR search_name IN (SELECT people.fold(name) FROM unnest(:names::text[]) AS name)
                        ORDER BY search_name, id
                        """)
                .param("codes", sourceCodes.toArray(String[]::new))
                .param("emails", texts(facts, RecordFacts::email))
                .param("birthDates", texts(facts, RecordFacts::birthDate))
                .param("names", texts(facts, RecordFacts::legalName))
                .query(JdbcOfficialRecordRepository::toRecord).list();
    }

    private static String[] texts(Collection<RecordFacts> facts, Function<RecordFacts, Object> field) {
        return facts.stream().map(field).filter(Objects::nonNull).map(Object::toString).toArray(String[]::new);
    }

    @Override
    public List<OfficialRecord> search(String name, int limit, int offset) {
        return jdbc.sql(SELECT + BY_NAME + "ORDER BY search_name, id LIMIT :limit OFFSET :offset")
                .param("name", name).param("limit", limit).param("offset", offset)
                .query(JdbcOfficialRecordRepository::toRecord).list();
    }

    @Override
    public int count(String name) {
        return jdbc.sql("SELECT count(*) FROM people.official_record " + BY_NAME).param("name", name)
                .query(Integer.class).single();
    }

    @Override
    public List<RecordChange> history(UUID recordId) {
        return jdbc.sql("SELECT r.id, r.account_id, r.source_code, r.reviewed_at, c.version, c.note, c.changed_by, "
                        + "c.changed_at, " + String.join(", ", Arrays.stream(FactColumns.NAMES.split(", "))
                                .map(column -> "c." + column).toList())
                        + " FROM people.official_record_change c JOIN people.official_record r ON r.id = c.record_id"
                        + " WHERE c.record_id = :record ORDER BY c.version DESC")
                .param(RECORD, recordId)
                .query((row, index) -> new RecordChange(toRecord(row, index), row.getString("note"),
                        row.getObject("changed_by", UUID.class),
                        row.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public boolean save(RecordChange change, int expectedVersion) {
        final OfficialRecord result = change.result();
        final int saved = with(change, jdbc.sql(expectedVersion == 0
                ? "INSERT INTO people.official_record (id, account_id, source_code, version, updated_at, "
                        + FactColumns.NAMES + ") VALUES (:record, :account, :code, :version, :at, "
                        + FactColumns.VALUES + ") ON CONFLICT DO NOTHING"
                : "UPDATE people.official_record SET (version, updated_at, " + FactColumns.NAMES
                        + ") = (:version, :at, " + FactColumns.VALUES
                        + ") WHERE id = :record AND version = :expected"))
                .param(ACCOUNT, result.accountId(), Types.OTHER)
                .param("code", result.sourceCode(), Types.VARCHAR).param("expected", expectedVersion).update();
        if (saved == 0) {
            return false;
        }
        with(change, jdbc.sql("INSERT INTO people.official_record_change (record_id, version, changed_at, note, "
                + "changed_by, " + FactColumns.NAMES + ") VALUES (:record, :version, :at, :note, :by, "
                + FactColumns.VALUES + ")"))
                .param("note", change.note()).param("by", change.changedBy()).update();
        return true;
    }

    @Override
    public boolean link(UUID recordId, UUID accountId, Instant when) {
        try {
            return jdbc.sql("UPDATE people.official_record SET account_id = :account, updated_at = :at "
                            + "WHERE id = :record AND account_id IS NULL")
                    .param(ACCOUNT, accountId).param("at", utc(when)).param(RECORD, recordId).update() == 1;
        } catch (DuplicateKeyException otherRecord) {
            return false;
        }
    }

    @Override
    public void markReviewed(UUID recordId, Instant when) {
        jdbc.sql("UPDATE people.official_record SET reviewed_at = :at WHERE id = :record")
                .param("at", utc(when)).param(RECORD, recordId).update();
    }

    @Override
    public void registerAccess(UUID recordId, UUID accountId, UUID readBy, Instant when) {
        jdbc.sql("INSERT INTO people.record_access (record_id, account_id, read_by, read_at) "
                        + "VALUES (:record, :account, :by, :at)")
                .param(RECORD, recordId, Types.OTHER).param(ACCOUNT, accountId, Types.OTHER).param("by", readBy)
                .param("at", utc(when)).update();
        // An alarm of the infrastructure counts these lines: keep the text.
        log.info("Personal file consulted by account {}", readBy);
    }

    private static JdbcClient.StatementSpec with(RecordChange change, JdbcClient.StatementSpec statement) {
        return FactColumns.bind(statement, change.result().facts())
                .param(RECORD, change.result().id())
                .param("version", change.result().version())
                .param("at", utc(change.changedAt()));
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static OfficialRecord toRecord(ResultSet row, int index) throws SQLException {
        return new OfficialRecord(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getString("source_code"), FactColumns.read(row), row.getObject("reviewed_at") != null,
                row.getInt("version"));
    }
}
