package com.koinonia.groups.persistence;

import com.koinonia.groups.model.gateways.InterestRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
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
    public Optional<Instant> find(UUID accountId) {
        return jdbc.sql("SELECT asked_at FROM groups.interest WHERE account_id = :account").param("account", accountId)
                .query(OffsetDateTime.class).optional().map(OffsetDateTime::toInstant);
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
