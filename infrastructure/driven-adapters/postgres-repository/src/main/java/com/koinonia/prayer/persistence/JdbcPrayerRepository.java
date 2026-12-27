package com.koinonia.prayer.persistence;

import com.koinonia.prayer.model.Audience;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerEvent;
import com.koinonia.prayer.model.PrayerStatus;
import com.koinonia.prayer.model.gateways.PrayerRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPrayerRepository implements PrayerRepository {
    private static final String SELECT = "SELECT * FROM prayer.prayer ";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcPrayerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Prayer> find(UUID id) {
        return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query(JdbcPrayerRepository::read).optional();
    }

    @Override
    public List<Prayer> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + "WHERE account_id = :account ORDER BY created_at DESC, id")
                .param(ACCOUNT, accountId).query(JdbcPrayerRepository::read).list();
    }

    @Override
    public List<Prayer> findShown(Instant now, int limit) {
        return jdbc.sql(SELECT + "WHERE status = 'PUBLISHED' AND audience = 'COMMUNITY' AND until > :now "
                        + "ORDER BY until DESC, id LIMIT :limit")
                .param("now", utc(now)).param("limit", limit).query(JdbcPrayerRepository::read).list();
    }

    @Override
    public List<Prayer> findShownIn(Collection<UUID> groupIds, Instant now, int limit) {
        return groupIds.isEmpty() ? List.of()
                : jdbc.sql(SELECT + "WHERE status = 'PUBLISHED' AND group_id IN (:groups) AND until > :now "
                                + "ORDER BY until DESC, id LIMIT :limit")
                        .param("groups", groupIds).param("now", utc(now)).param("limit", limit)
                        .query(JdbcPrayerRepository::read).list();
    }

    @Override
    public List<Prayer> findWaiting(Instant now) {
        return jdbc.sql(SELECT + """
                        WHERE status = 'IN_REVIEW' OR (status = 'OPEN' AND audience = 'PASTORS')
                           OR (status = 'PUBLISHED' AND flagged AND until > :now)
                        ORDER BY flagged DESC, changed_at, id
                        """)
                .param("now", utc(now)).query(JdbcPrayerRepository::read).list();
    }

    @Override
    public void add(Prayer prayer) {
        write("""
                INSERT INTO prayer.prayer (id, account_id, audience, group_id, anonymous, body, thanks, status, note,
                                           until, flagged, created_at, changed_at, version)
                VALUES (:id, :account, :audience, :group, :anonymous, :body, :thanks, :status, :note, :until,
                        :flagged, :created, :changed, :version)
                """, prayer);
    }

    @Override
    public boolean update(Prayer prayer) {
        return write("""
                UPDATE prayer.prayer SET audience = :audience, group_id = :group, anonymous = :anonymous, body = :body,
                    thanks = :thanks, status = :status, note = :note, until = :until, flagged = :flagged,
                    created_at = :created, changed_at = :changed, version = :version
                WHERE id = :id AND account_id = :account AND version = :version - 1
                """, prayer) == 1;
    }

    private int write(String sql, Prayer prayer) {
        return jdbc.sql(sql).param("id", prayer.id()).param(ACCOUNT, prayer.accountId())
                .param("audience", prayer.audience().name()).param("group", prayer.groupId(), Types.OTHER)
                .param("anonymous", prayer.anonymous()).param("body", prayer.text())
                .param("thanks", prayer.thanks(), Types.VARCHAR)
                .param("status", prayer.status().name()).param("note", prayer.note(), Types.VARCHAR)
                .param("until", prayer.until() == null ? null : utc(prayer.until()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("flagged", prayer.flagged()).param("created", utc(prayer.createdAt()))
                .param("changed", utc(prayer.changedAt())).param("version", prayer.version()).update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM prayer.prayer WHERE id = :id").param("id", id).update();
    }

    @Override
    public void log(PrayerEvent event) {
        jdbc.sql("INSERT INTO prayer.prayer_event (prayer_id, kind, done_by, done_at) "
                        + "VALUES (:prayer, :kind, :by, :at)")
                .param("prayer", event.prayerId()).param("kind", event.kind().name()).param("by", event.by())
                .param("at", utc(event.when())).update();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM prayer.prayer WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int deleteEndedBefore(Instant when) {
        return jdbc.sql("DELETE FROM prayer.prayer WHERE (status = 'ENDED' AND changed_at < :when) "
                        + "OR (status = 'PUBLISHED' AND until < :when)")
                .param("when", utc(when)).update();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        final OffsetDateTime when = row.getObject(column, OffsetDateTime.class);
        return when == null ? null : when.toInstant();
    }

    private static Prayer read(ResultSet row, int index) throws SQLException {
        return new Prayer(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                Audience.valueOf(row.getString("audience")), row.getObject("group_id", UUID.class),
                row.getBoolean("anonymous"), row.getString("body"),
                row.getString("thanks"), PrayerStatus.valueOf(row.getString("status")), row.getString("note"),
                instant(row, "until"), row.getBoolean("flagged"), instant(row, "created_at"),
                instant(row, "changed_at"), row.getInt("version"));
    }
}
