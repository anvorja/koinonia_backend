package com.koinonia.access.persistence;

import com.koinonia.access.model.gateways.TemporaryAccessRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTemporaryAccessRepository implements TemporaryAccessRepository {
    private static final int BATCH = 200;

    private final JdbcClient jdbc;

    JdbcTemporaryAccessRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(UUID accountId, Instant expiresAt) {
        jdbc.sql("""
                        INSERT INTO access.temporary_access (account_id, expires_at) VALUES (:account, :expires)
                        ON CONFLICT (account_id) DO UPDATE SET expires_at = :expires
                        """)
                .param("account", accountId).param("expires", expiresAt.atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public List<UUID> findExpired(Instant now) {
        return jdbc.sql("""
                        SELECT account_id FROM access.temporary_access WHERE expires_at <= :now
                        ORDER BY expires_at LIMIT :batch
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC)).param("batch", BATCH).query(UUID.class).list();
    }

    @Override
    public boolean removeExpired(UUID accountId, Instant now) {
        return jdbc.sql("DELETE FROM access.temporary_access WHERE account_id = :account AND expires_at <= :now")
                .param("account", accountId).param("now", now.atOffset(ZoneOffset.UTC)).update() == 1;
    }
}
