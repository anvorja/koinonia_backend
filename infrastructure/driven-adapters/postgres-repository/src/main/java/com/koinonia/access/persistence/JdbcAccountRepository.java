package com.koinonia.access.persistence;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.AccountRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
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
    public void updateDisplayName(UUID accountId, String displayName) {
        jdbc.sql("UPDATE access.account SET display_name = :displayName, updated_at = now() WHERE id = :id")
                .param("displayName", displayName)
                .param("id", accountId)
                .update();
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
