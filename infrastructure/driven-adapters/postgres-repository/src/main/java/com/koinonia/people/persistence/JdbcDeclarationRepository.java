package com.koinonia.people.persistence;

import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.gateways.DeclarationRepository;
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
class JdbcDeclarationRepository implements DeclarationRepository {
    private static final String SELECT = "SELECT account_id, phone, reference, status, version, sent_at, answer, "
            + FactColumns.NAMES + " FROM people.declaration ";
    private static final String SENT = "phone, reference, version, sent_at, " + FactColumns.NAMES;
    private static final String SENT_VALUES = ":phone, :reference, :version, :sentAt, " + FactColumns.VALUES;
    private static final String SEEN = " WHERE account_id = :account AND status = 'OPEN' AND version = :version";
    private static final String ACCOUNT = "account";
    private static final String VERSION = "version";

    private final JdbcClient jdbc;

    JdbcDeclarationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Declaration> find(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account").param(ACCOUNT, accountId)
                .query(JdbcDeclarationRepository::toDeclaration).optional();
    }

    @Override
    public List<Declaration> findOpen(int limit) {
        return jdbc.sql(SELECT + "WHERE status = 'OPEN' ORDER BY sent_at, account_id LIMIT :limit")
                .param("limit", limit).query(JdbcDeclarationRepository::toDeclaration).list();
    }

    @Override
    public boolean save(Declaration declaration) {
        final String sql = declaration.version() == 1
                ? "INSERT INTO people.declaration (account_id, status, " + SENT + ") VALUES (:account, 'OPEN', "
                        + SENT_VALUES + ") ON CONFLICT DO NOTHING"
                : "UPDATE people.declaration SET (status, answer, answered_by, " + SENT
                        + ") = ('OPEN', NULL, NULL, " + SENT_VALUES
                        + ") WHERE account_id = :account AND version = :version - 1";
        return FactColumns.bind(jdbc.sql(sql), declaration.facts())
                .param(ACCOUNT, declaration.accountId())
                .param("phone", declaration.phone(), Types.VARCHAR)
                .param("reference", declaration.reference(), Types.VARCHAR)
                .param(VERSION, declaration.version())
                .param("sentAt", declaration.sentAt().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public boolean reject(Declaration declaration, UUID answeredBy) {
        return jdbc.sql("UPDATE people.declaration SET status = 'REJECTED', answer = :answer, answered_by = :by" + SEEN)
                .param("answer", declaration.answer()).param("by", answeredBy)
                .param(ACCOUNT, declaration.accountId()).param(VERSION, declaration.version()).update() == 1;
    }

    @Override
    public boolean accept(Declaration declaration) {
        return jdbc.sql("DELETE FROM people.declaration" + SEEN).param(ACCOUNT, declaration.accountId())
                .param(VERSION, declaration.version()).update() == 1;
    }

    @Override
    public void delete(UUID accountId) {
        jdbc.sql("DELETE FROM people.declaration WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    private static Declaration toDeclaration(ResultSet row, int index) throws SQLException {
        return new Declaration(row.getObject("account_id", UUID.class), FactColumns.read(row),
                row.getString("phone"), row.getString("reference"),
                Declaration.Status.valueOf(row.getString("status")), row.getInt(VERSION),
                row.getObject("sent_at", OffsetDateTime.class).toInstant(), row.getString("answer"));
    }
}
