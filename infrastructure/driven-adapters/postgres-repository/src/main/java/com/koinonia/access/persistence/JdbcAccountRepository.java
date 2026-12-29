package com.koinonia.access.persistence;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.VerificationChange;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.AccountRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAccountRepository implements AccountRepository {
    private final JdbcClient jdbc;

    JdbcAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Account> findBySubject(String subject) {
        return jdbc.sql("""
                        SELECT id, identity_subject, display_name, status, verification
                        FROM access.account
                        WHERE identity_subject = :subject
                        """)
                .param("subject", subject)
                .query(JdbcAccountRepository::toAccount)
                .optional();
    }

    @Override
    public Optional<Account> findById(UUID accountId) {
        return jdbc.sql("""
                        SELECT id, identity_subject, display_name, status, verification
                        FROM access.account
                        WHERE id = :id
                        """)
                .param("id", accountId)
                .query(JdbcAccountRepository::toAccount)
                .optional();
    }

    @Override
    public List<Account> findAll(Collection<UUID> accountIds) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT id, identity_subject, display_name, status, verification
                        FROM access.account
                        WHERE id IN (:ids)
                        """)
                .param("ids", accountIds)
                .query(JdbcAccountRepository::toAccount)
                .list();
    }

    @Override
    public List<Account> search(String text, int limit) {
        return jdbc.sql("""
                        SELECT id, identity_subject, display_name, status, verification
                        FROM access.account
                        WHERE (strpos(translate(lower(display_name), 'áéíóúüñ', 'aeiouun'),
                                      translate(lower(:text), 'áéíóúüñ', 'aeiouun')) > 0
                               OR right(id::text, 8) = :code)
                          AND identity_subject NOT LIKE 'erased:%'
                        ORDER BY lower(display_name), id
                        LIMIT :limit
                        """)
                .param("text", text)
                .param("code", text.toLowerCase(Locale.ROOT))
                .param("limit", limit)
                .query(JdbcAccountRepository::toAccount)
                .list();
    }

    @Override
    public Optional<Account> findByCode(String code) {
        final List<Account> found = jdbc.sql("""
                        SELECT id, identity_subject, display_name, status, verification
                        FROM access.account
                        WHERE right(id::text, 8) = :code AND identity_subject NOT LIKE 'erased:%'
                        LIMIT 2
                        """)
                .param("code", code.toLowerCase(Locale.ROOT))
                .query(JdbcAccountRepository::toAccount)
                .list();
        return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
    }

    @Override
    public List<Account> findWithRoles(Instant now, int limit) {
        return jdbc.sql("""
                        SELECT id, identity_subject, display_name, status, verification
                        FROM access.account a
                        WHERE EXISTS (SELECT 1 FROM access.role_assignment r
                                      WHERE r.account_id = a.id AND r.ended_at IS NULL
                                        AND (r.expires_at IS NULL OR r.expires_at > :now))
                        ORDER BY lower(display_name), id
                        LIMIT :limit
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("limit", limit)
                .query(JdbcAccountRepository::toAccount)
                .list();
    }

    @Override
    public int count() {
        return jdbc.sql("SELECT count(*) FROM access.account WHERE identity_subject NOT LIKE 'erased:%'")
                .query(Integer.class).single();
    }

    @Override
    public Account createIfAbsent(Account account) {
        jdbc.sql("""
                        INSERT INTO access.account (id, identity_subject, display_name, status, verification)
                        VALUES (:id, :subject, :displayName, :status, :verification)
                        ON CONFLICT (identity_subject) DO NOTHING
                        """)
                .param("id", account.id())
                .param("subject", account.subject())
                .param("displayName", account.displayName())
                .param("status", account.status().name())
                .param("verification", account.verification().name())
                .update();
        return findBySubject(account.subject()).orElseThrow();
    }

    @Override
    public boolean changeVerification(VerificationChange change) {
        // One statement, so there is never a change without its record.
        return jdbc.sql("""
                        WITH changed AS (
                            UPDATE access.account SET verification = :current, updated_at = now()
                            WHERE id = :account AND verification = :previous
                            RETURNING id)
                        INSERT INTO access.verification_change
                            (id, account_id, previous, current, changed_by, invitation_id, changed_at)
                        SELECT :id, id, :previous, :current, :changedBy, :invitation, :changedAt FROM changed
                        """)
                .param("id", UUID.randomUUID())
                .param("account", change.accountId())
                .param("previous", change.previous().name())
                .param("current", change.current().name())
                .param("changedBy", change.changedBy())
                .param("invitation", change.invitationId(), Types.OTHER)
                .param("changedAt", change.changedAt().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public boolean changeStatus(StatusChange change) {
        return jdbc.sql("""
                        WITH changed AS (
                            UPDATE access.account SET status = :current, updated_at = now()
                            WHERE id = :account AND status = :previous
                            RETURNING id)
                        INSERT INTO access.status_change
                            (id, account_id, previous, current, reason, until, changed_by, changed_at)
                        SELECT :id, id, :previous, :current, :reason, :until, :changedBy, :changedAt FROM changed
                        """)
                .param("id", UUID.randomUUID())
                .param("account", change.accountId())
                .param("previous", change.previous().name())
                .param("current", change.current().name())
                .param("reason", change.reason(), Types.VARCHAR)
                .param("until", change.until() == null ? null : change.until().atOffset(ZoneOffset.UTC),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .param("changedBy", change.changedBy(), Types.OTHER)
                .param("changedAt", change.changedAt().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public List<StatusChange> findStops(Collection<UUID> accountIds) {
        if (accountIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        SELECT DISTINCT ON (c.account_id)
                               c.account_id, c.previous, c.current, c.reason, c.until, c.changed_by, c.changed_at
                        FROM access.status_change c
                        JOIN access.account a ON a.id = c.account_id AND a.status = c.current
                        WHERE c.account_id IN (:ids) AND a.status <> 'ACTIVE' AND a.identity_subject NOT LIKE 'erased:%'
                        ORDER BY c.account_id, c.changed_at DESC
                        """)
                .param("ids", accountIds)
                .query((row, index) -> new StatusChange(
                        row.getObject("account_id", UUID.class),
                        AccountStatus.valueOf(row.getString("previous")),
                        AccountStatus.valueOf(row.getString("current")),
                        row.getString("reason"),
                        toInstant(row.getObject("until", OffsetDateTime.class)),
                        row.getObject("changed_by", UUID.class),
                        row.getObject("changed_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Override
    public List<UUID> findCommunity() {
        return jdbc.sql("SELECT id FROM access.account WHERE status = 'ACTIVE' AND verification = 'VERIFIED'")
                .query(UUID.class).list();
    }

    @Override
    public List<UUID> findLapsed(AccountStatus status, Instant now) {
        return jdbc.sql("""
                        SELECT id FROM (
                            SELECT DISTINCT ON (a.id) a.id, c.until
                            FROM access.account a
                            JOIN access.status_change c ON c.account_id = a.id AND c.current = a.status
                            WHERE a.status = :status AND a.identity_subject NOT LIKE 'erased:%'
                            ORDER BY a.id, c.changed_at DESC) AS latest
                        WHERE until <= :now
                        """)
                .param("status", status.name())
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query(UUID.class)
                .list();
    }

    @Override
    public void erase(UUID accountId) {
        for (final String statement : List.of(
                "DELETE FROM access.web_session WHERE principal_name = "
                        + "(SELECT identity_subject FROM access.account WHERE id = :id)",
                "DELETE FROM access.temporary_access WHERE account_id = :id",
                "UPDATE access.invitation SET invitee = 'Cuenta borrada' WHERE used_by = :id",
                "UPDATE access.account SET identity_subject = 'erased:' || id, display_name = NULL, "
                        + "verification = 'NOT_STARTED', updated_at = now() WHERE id = :id AND status = 'CLOSED'")) {
            jdbc.sql(statement).param("id", accountId).update();
        }
    }

    @Override
    public void updateDisplayName(UUID accountId, String displayName) {
        jdbc.sql("UPDATE access.account SET display_name = :displayName, updated_at = now() WHERE id = :id")
                .param("displayName", displayName)
                .param("id", accountId)
                .update();
    }

    private static Instant toInstant(OffsetDateTime given) {
        return given == null ? null : given.toInstant();
    }

    private static Account toAccount(ResultSet row, int index) throws SQLException {
        return new Account(
                row.getObject("id", UUID.class),
                row.getString("identity_subject"),
                row.getString("display_name"),
                AccountStatus.valueOf(row.getString("status")),
                VerificationStatus.valueOf(row.getString("verification")));
    }
}
