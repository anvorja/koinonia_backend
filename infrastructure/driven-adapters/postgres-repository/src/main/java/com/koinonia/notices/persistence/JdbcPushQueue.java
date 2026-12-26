package com.koinonia.notices.persistence;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.PushQueue;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPushQueue implements PushQueue {
    private final JdbcClient jdbc;

    JdbcPushQueue(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Half a minute until the second attempt, and twice as long before each of the next ones. */
    @Override
    public Optional<Notice> take(Instant now, Instant since, int maxAttempts) {
        return jdbc.sql("""
                        UPDATE notices.notice SET push_attempts = push_attempts + 1,
                            push_after = :now + interval '30 seconds' * power(2, push_attempts)
                        WHERE id = (
                            SELECT id FROM notices.notice
                            WHERE push_after <= :now AND created_at > :since AND read_at IS NULL
                              AND push_attempts < :max
                            ORDER BY (kind = :urgent) DESC, created_at LIMIT 1
                            FOR UPDATE SKIP LOCKED)
                        RETURNING id, account_id, kind, created_at, read_at
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("since", since.atOffset(ZoneOffset.UTC))
                .param("max", maxAttempts)
                .param("urgent", NoticeKind.URGENT_REPORT.name())
                .query(JdbcNoticeRepository::read).optional();
    }

    @Override
    public void finish(UUID noticeId) {
        jdbc.sql("UPDATE notices.notice SET push_after = NULL WHERE id = :id").param("id", noticeId).update();
    }
}
