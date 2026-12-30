package com.koinonia.access.persistence;

import com.koinonia.access.model.AuthenticatorRemoval;
import com.koinonia.access.model.gateways.AuthenticatorRemovals;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAuthenticatorRemovals implements AuthenticatorRemovals {
    private final JdbcClient jdbc;

    JdbcAuthenticatorRemovals(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(AuthenticatorRemoval removal) {
        jdbc.sql("""
                        INSERT INTO access.authenticator_removal (id, account_id, removed_by, removed_at)
                        VALUES (:id, :account, :by, :at)
                        """)
                .param("id", UUID.randomUUID())
                .param("account", removal.accountId())
                .param("by", removal.removedBy())
                .param("at", removal.removedAt().atOffset(ZoneOffset.UTC))
                .update();
    }
}
