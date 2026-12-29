package com.koinonia.notices.persistence;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.NoticeRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcNoticeRepository implements NoticeRepository {
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcNoticeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(List<Notice> notices, Set<UUID> silenced) {
        // A handful of people at most.
        notices.forEach(notice -> jdbc.sql("INSERT INTO notices.notice (id, account_id, kind, created_at, push_after) "
                        + "VALUES (:id, :account, :kind, :at, :push)")
                .param("id", notice.id())
                .param(ACCOUNT, notice.accountId())
                .param("kind", notice.kind().name())
                .param("at", utc(notice.createdAt()))
                .param("push", silenced.contains(notice.accountId()) ? null : utc(notice.createdAt()),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .update());
    }

    @Override
    public List<Notice> findByAccount(UUID accountId, int limit) {
        return jdbc.sql("SELECT id, account_id, kind, created_at, read_at FROM notices.notice "
                        + "WHERE account_id = :account ORDER BY created_at DESC, id LIMIT :limit")
                .param(ACCOUNT, accountId).param("limit", limit).query(JdbcNoticeRepository::read).list();
    }

    @Override
    public int countUnread(UUID accountId) {
        return jdbc.sql("SELECT count(*) FROM notices.notice WHERE account_id = :account AND read_at IS NULL")
                .param(ACCOUNT, accountId).query(Integer.class).single();
    }

    @Override
    public void markRead(UUID accountId, Instant until, Instant now) {
        jdbc.sql("UPDATE notices.notice SET read_at = :now "
                        + "WHERE account_id = :account AND read_at IS NULL AND created_at <= :until")
                .param("now", utc(now)).param(ACCOUNT, accountId).param("until", utc(until)).update();
    }

    @Override
    public int deleteBefore(Instant when) {
        return jdbc.sql("DELETE FROM notices.notice WHERE created_at < :when").param("when", utc(when)).update();
    }

    static Notice read(ResultSet row, int index) throws SQLException {
        final OffsetDateTime readAt = row.getObject("read_at", OffsetDateTime.class);
        return new Notice(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                NoticeKind.valueOf(row.getString("kind")),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                readAt == null ? null : readAt.toInstant());
    }

    private static OffsetDateTime utc(Instant value) {
        return value.atOffset(ZoneOffset.UTC);
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM notices.notice WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }
}
