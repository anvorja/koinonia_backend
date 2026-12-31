package com.koinonia.retention.persistence;

import com.koinonia.retention.model.Erasure;
import com.koinonia.retention.model.Expired;
import com.koinonia.retention.model.gateways.ExpiredData;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcExpiredData implements ExpiredData {
    private final JdbcClient jdbc;

    JdbcExpiredData(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int count(Expired kind) {
        return jdbc.sql("SELECT retention.due(:kind)").param("kind", kind.name()).query(Integer.class).single();
    }

    @Override
    public boolean erase(Expired kind, int amount, UUID by) {
        return jdbc.sql("SELECT retention.erase(:kind, :amount, :by)").param("kind", kind.name())
                .param("amount", amount).param("by", by).query(Boolean.class).single();
    }

    @Override
    public List<Erasure> findLast(int most) {
        return jdbc.sql("SELECT kind, amount, done_at FROM retention.erasure ORDER BY done_at DESC LIMIT :most")
                .param("most", most).query((row, index) -> new Erasure(Expired.valueOf(row.getString("kind")),
                        row.getInt("amount"), row.getTimestamp("done_at").toInstant())).list();
    }

    @Override
    public Optional<Instant> lastReminder() {
        return jdbc.sql("SELECT told_at FROM retention.reminder")
                .query((row, index) -> row.getTimestamp("told_at").toInstant()).optional();
    }

    @Override
    public void reminded(Instant when) {
        jdbc.sql("""
                INSERT INTO retention.reminder (told_at) VALUES (:at)
                ON CONFLICT (only_one) DO UPDATE SET told_at = excluded.told_at""")
                .param("at", when.atOffset(ZoneOffset.UTC)).update();
    }
}
