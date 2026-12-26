package com.koinonia.notices.model.gateways;

import com.koinonia.notices.model.Notice;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NoticeRepository {
    void add(List<Notice> notices);

    /** The newest first. */
    List<Notice> findByAccount(UUID accountId, int limit);

    int countUnread(UUID accountId);

    /** Only those sent until then: one that arrives while the list is open stays unread. */
    void markRead(UUID accountId, Instant until, Instant now);

    int deleteBefore(Instant when);
}
