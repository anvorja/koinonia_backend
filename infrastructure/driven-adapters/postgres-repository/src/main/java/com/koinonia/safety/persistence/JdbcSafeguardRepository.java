package com.koinonia.safety.persistence;

import com.koinonia.safety.model.gateways.SafeguardRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSafeguardRepository implements SafeguardRepository {
    private final JdbcClient jdbc;

    JdbcSafeguardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void block(UUID blocker, UUID blocked, Instant at) {
        jdbc.sql("INSERT INTO safety.block (blocker_id, blocked_id, created_at) VALUES (:blocker, :blocked, :at) "
                        + "ON CONFLICT DO NOTHING")
                .param("blocker", blocker).param("blocked", blocked).param("at", at.atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void unblock(UUID blocker, UUID blocked) {
        jdbc.sql("DELETE FROM safety.block WHERE blocker_id = :blocker AND blocked_id = :blocked")
                .param("blocker", blocker).param("blocked", blocked).update();
    }

    @Override
    public void forget(UUID accountId) {
        jdbc.sql("DELETE FROM safety.block WHERE blocker_id = :account OR blocked_id = :account")
                .param("account", accountId).update();
    }

    @Override
    public List<UUID> findBlocked(UUID blocker) {
        return jdbc.sql("SELECT blocked_id FROM safety.block WHERE blocker_id = :blocker "
                        + "ORDER BY created_at DESC, blocked_id")
                .param("blocker", blocker).query(UUID.class).list();
    }

    @Override
    public boolean existsBlockBetween(UUID one, UUID other) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM safety.block
                                       WHERE (blocker_id = :one AND blocked_id = :other)
                                          OR (blocker_id = :other AND blocked_id = :one))
                        """)
                .param("one", one).param("other", other).query(Boolean.class).single();
    }

    @Override
    public boolean hideProfile(UUID accountId, UUID reportId, Instant at) {
        return jdbc.sql("INSERT INTO safety.hidden_profile (account_id, report_id, hidden_at) "
                        + "VALUES (:account, :report, :at) ON CONFLICT DO NOTHING")
                .param("account", accountId).param("report", reportId).param("at", at.atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public boolean showProfile(UUID accountId) {
        return jdbc.sql("DELETE FROM safety.hidden_profile WHERE account_id = :account")
                .param("account", accountId).update() == 1;
    }

    @Override
    public boolean isProfileHidden(UUID accountId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM safety.hidden_profile WHERE account_id = :account)")
                .param("account", accountId).query(Boolean.class).single();
    }

    @Override
    public Set<UUID> findApart(UUID one, Collection<UUID> others) {
        return new HashSet<>(jdbc.sql("""
                        SELECT blocked_id FROM safety.block WHERE blocker_id = :one AND blocked_id = ANY (:others)
                        UNION SELECT blocker_id FROM safety.block WHERE blocked_id = :one AND blocker_id = ANY (:others)
                        """)
                .param("one", one).param("others", others.toArray(UUID[]::new)).query(UUID.class).list());
    }

    @Override
    public Set<UUID> findHidden(Collection<UUID> accountIds) {
        return new HashSet<>(jdbc.sql("SELECT account_id FROM safety.hidden_profile WHERE account_id = ANY (:accounts)")
                .param("accounts", accountIds.toArray(UUID[]::new)).query(UUID.class).list());
    }
}
