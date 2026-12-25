package com.koinonia.access.persistence;

import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.gateways.AttemptRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAttemptRepository implements AttemptRepository {
    private final JdbcClient jdbc;

    JdbcAttemptRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** One statement, so simultaneous attempts, even in several servers, are all counted. */
    @Override
    public Attempts add(UUID accountId, LimitedAction action, Duration period, Instant now) {
        return jdbc.sql("""
                        INSERT INTO access.attempt AS a (account_id, action, started_at, count)
                        VALUES (:account, :action, :now, 1)
                        ON CONFLICT (account_id, action) DO UPDATE SET
                            started_at = CASE WHEN a.started_at <= :over THEN :now ELSE a.started_at END,
                            count = CASE WHEN a.started_at <= :over THEN 1 ELSE a.count + 1 END
                        RETURNING count, started_at
                        """)
                .param("account", accountId)
                .param("action", action.name())
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("over", now.minus(period).atOffset(ZoneOffset.UTC))
                .query((row, index) -> new Attempts(row.getInt("count"),
                        row.getObject("started_at", OffsetDateTime.class).toInstant()))
                .single();
    }
}
