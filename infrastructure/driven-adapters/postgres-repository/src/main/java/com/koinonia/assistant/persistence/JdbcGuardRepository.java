package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.Period;
import com.koinonia.assistant.model.gateways.GuardRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Each count is one statement, so simultaneous questions, even in several servers, are all counted. */
@Repository
class JdbcGuardRepository implements GuardRepository {
    private static final String ACCOUNT = "account";
    private static final String NOW = "now";
    private static final String OVER = "over";
    private static final String UNTIL = "until";

    private final JdbcClient jdbc;

    JdbcGuardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Instant> pausedUntil(UUID accountId, Instant now) {
        return jdbc.sql("SELECT ends_at FROM assistant.pause WHERE account_id = :account AND ends_at > :now "
                        + "ORDER BY ends_at DESC LIMIT 1")
                .param(ACCOUNT, accountId).param(NOW, Rows.at(now)).query(OffsetDateTime.class).optional()
                .map(OffsetDateTime::toInstant);
    }

    @Override
    public int pausesSince(UUID accountId, Instant start) {
        return jdbc.sql("SELECT count(*) FROM assistant.pause WHERE account_id = :account AND started_at > :start")
                .param(ACCOUNT, accountId).param("start", Rows.at(start)).query(Integer.class).single();
    }

    @Override
    public void pause(UUID accountId, Instant since, Instant until) {
        jdbc.sql("INSERT INTO assistant.pause (account_id, started_at, ends_at) VALUES (:account, :now, :until) "
                        + "ON CONFLICT DO NOTHING")
                .param(ACCOUNT, accountId).param(NOW, Rows.at(since)).param(UNTIL, Rows.at(until)).update();
        jdbc.sql("DELETE FROM assistant.strike WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public Count add(UUID owner, Period period, Instant now) {
        return jdbc.sql("""
                INSERT INTO assistant.quota AS q (owner, period, started_at, made) VALUES (:owner, :period, :now, 1)
                ON CONFLICT (owner, period) DO UPDATE SET
                    started_at = CASE WHEN q.started_at <= :over THEN :now ELSE q.started_at END,
                    made = CASE WHEN q.started_at <= :over THEN 1 ELSE q.made + 1 END
                RETURNING made, started_at""")
                .param("owner", owner).param("period", period.name()).param(NOW, Rows.at(now))
                .param(OVER, Rows.at(now.minus(period.length())))
                .query((row, number) -> new Count(row.getInt("made"), Rows.instant(row, "started_at"))).single();
    }

    @Override
    public int strike(UUID accountId, Duration within, Instant now) {
        return jdbc.sql("""
                INSERT INTO assistant.strike AS s (account_id, started_at, made) VALUES (:account, :now, 1)
                ON CONFLICT (account_id) DO UPDATE SET
                    started_at = CASE WHEN s.started_at <= :over THEN :now ELSE s.started_at END,
                    made = CASE WHEN s.started_at <= :over THEN 1 ELSE s.made + 1 END
                RETURNING made""")
                .param(ACCOUNT, accountId).param(NOW, Rows.at(now)).param(OVER, Rows.at(now.minus(within)))
                .query(Integer.class).single();
    }

    @Override
    public boolean enter(UUID accountId, UUID turn, Instant now, Instant until, int most) {
        jdbc.sql("DELETE FROM assistant.turn WHERE ends_at <= :now").param(NOW, Rows.at(now)).update();
        return jdbc.sql("""
                INSERT INTO assistant.turn (account_id, id, ends_at)
                SELECT :account, :turn, :until WHERE (SELECT count(*) FROM assistant.turn) < :most
                ON CONFLICT (account_id) DO NOTHING""")
                .param(ACCOUNT, accountId).param("turn", turn).param(UNTIL, Rows.at(until)).param("most", most)
                .update() == 1;
    }

    @Override
    public void leave(UUID turn) {
        jdbc.sql("DELETE FROM assistant.turn WHERE id = :turn").param("turn", turn).update();
    }

    @Override
    public void forget(Instant pausesBefore, Instant countsBefore) {
        jdbc.sql("DELETE FROM assistant.pause WHERE started_at <= :over").param(OVER, Rows.at(pausesBefore)).update();
        jdbc.sql("DELETE FROM assistant.quota WHERE started_at <= :over").param(OVER, Rows.at(countsBefore)).update();
        jdbc.sql("DELETE FROM assistant.strike WHERE started_at <= :over").param(OVER, Rows.at(countsBefore)).update();
    }
}
