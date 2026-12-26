package com.koinonia.prayer.persistence;

import com.koinonia.prayer.model.gateways.PrayerListRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPrayerListRepository implements PrayerListRepository {
    private static final String ACCOUNT = "account";
    private static final String PRAYER = "prayer";
    private static final String WEEK = "week";

    private final JdbcClient jdbc;

    JdbcPrayerListRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<UUID> saved(UUID accountId) {
        return Set.copyOf(jdbc.sql("SELECT prayer_id FROM prayer.saved WHERE account_id = :account")
                .param(ACCOUNT, accountId).query(UUID.class).list());
    }

    @Override
    public void save(UUID accountId, UUID prayerId, Instant when) {
        // The request may be deleted at this very moment: then there is nothing to save.
        jdbc.sql("""
                        INSERT INTO prayer.saved (account_id, prayer_id, saved_at)
                        SELECT :account, id, :at FROM prayer.prayer WHERE id = :prayer ON CONFLICT DO NOTHING
                        """)
                .param(ACCOUNT, accountId).param(PRAYER, prayerId).param("at", when.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void remove(UUID accountId, UUID prayerId) {
        jdbc.sql("DELETE FROM prayer.saved WHERE account_id = :account AND prayer_id = :prayer")
                .param(ACCOUNT, accountId).param(PRAYER, prayerId).update();
    }

    @Override
    public boolean isReminded(UUID accountId) {
        return jdbc.sql("SELECT count(*) FROM prayer.reminder WHERE account_id = :account")
                .param(ACCOUNT, accountId).query(Integer.class).single() > 0;
    }

    @Override
    public void remind(UUID accountId, LocalDate week) {
        jdbc.sql("INSERT INTO prayer.reminder (account_id, last_week) VALUES (:account, :week) ON CONFLICT DO NOTHING")
                .param(ACCOUNT, accountId).param(WEEK, week).update();
    }

    @Override
    public void stopReminding(UUID accountId) {
        jdbc.sql("DELETE FROM prayer.reminder WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public List<UUID> takeForWeek(LocalDate week, Instant now) {
        return jdbc.sql("""
                        UPDATE prayer.reminder r SET last_week = :week
                        WHERE last_week < :week AND EXISTS (
                            SELECT FROM prayer.saved s JOIN prayer.prayer p ON p.id = s.prayer_id
                            WHERE s.account_id = r.account_id AND p.status = 'PUBLISHED' AND p.until > :now)
                        RETURNING account_id
                        """)
                .param(WEEK, week).param("now", now.atOffset(ZoneOffset.UTC)).query(UUID.class).list();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM prayer.saved WHERE account_id = :account").param(ACCOUNT, accountId).update();
        stopReminding(accountId);
    }
}
