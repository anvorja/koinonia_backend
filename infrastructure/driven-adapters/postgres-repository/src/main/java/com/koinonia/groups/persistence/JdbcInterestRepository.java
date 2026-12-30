package com.koinonia.groups.persistence;

import com.koinonia.groups.model.Wish;
import com.koinonia.groups.model.gateways.InterestRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcInterestRepository implements InterestRepository {
    private final JdbcClient jdbc;

    JdbcInterestRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Wish> find(UUID accountId) {
        return jdbc.sql("SELECT * FROM groups.interest WHERE account_id = :account").param("account", accountId)
                .query((row, index) -> wish(row)).optional();
    }

    @Override
    public Set<UUID> findAll() {
        return new HashSet<>(jdbc.sql("SELECT account_id FROM groups.interest").query(UUID.class).list());
    }

    @Override
    public void save(UUID accountId, Instant when) {
        jdbc.sql("INSERT INTO groups.interest (account_id, asked_at) VALUES (:account, :at) ON CONFLICT DO NOTHING")
                .param("account", accountId).param("at", when.atOffset(ZoneOffset.UTC)).update();
    }

    @Override
    public void need(UUID accountId, boolean near, boolean stepFree) {
        jdbc.sql("UPDATE groups.interest SET near = :near, step_free = :stepFree WHERE account_id = :account")
                .param("near", near).param("stepFree", stepFree).param("account", accountId).update();
    }

    @Override
    public Map<UUID, Wish> findAll(Collection<UUID> accountIds) {
        final Map<UUID, Wish> found = new HashMap<>();
        if (!accountIds.isEmpty()) {
            jdbc.sql("SELECT * FROM groups.interest WHERE account_id IN (:accounts)").param("accounts", accountIds)
                    .query((row, index) -> found.put(row.getObject("account_id", UUID.class), wish(row))).list();
        }
        return found;
    }

    @Override
    public Set<UUID> takeUntold(Collection<UUID> accountIds, Instant before, Instant now) {
        return accountIds.isEmpty() ? Set.of() : new HashSet<>(jdbc.sql("""
                UPDATE groups.interest SET told_at = :now
                WHERE account_id IN (:accounts) AND (told_at IS NULL OR told_at < :before) RETURNING account_id""")
                .param("now", now.atOffset(ZoneOffset.UTC)).param("before", before.atOffset(ZoneOffset.UTC))
                .param("accounts", accountIds).query(UUID.class).list());
    }

    private static Wish wish(ResultSet row) throws SQLException {
        return new Wish(row.getObject("asked_at", OffsetDateTime.class).toInstant(), row.getBoolean("near"),
                row.getBoolean("step_free"));
    }

    @Override
    public void delete(Collection<UUID> accountIds) {
        if (!accountIds.isEmpty()) {
            jdbc.sql("DELETE FROM groups.interest WHERE account_id IN (:accounts)").param("accounts", accountIds)
                    .update();
        }
    }

    @Override
    public int deleteBefore(Instant when) {
        return jdbc.sql("DELETE FROM groups.interest WHERE asked_at < :when")
                .param("when", when.atOffset(ZoneOffset.UTC)).update();
    }
}
