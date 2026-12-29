package com.koinonia.notices.model.gateways;

import com.koinonia.notices.model.Notice;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface NoticeRepository {
    /** @param silenced who finds it in the list of the application, and not on their phones */
    void add(List<Notice> notices, Set<UUID> silenced);

    /** The newest first. */
    List<Notice> findByAccount(UUID accountId, int limit);

    int countUnread(UUID accountId);

    /** Only those sent until then: one that arrives while the list is open stays unread. */
    void markRead(UUID accountId, Instant until, Instant now);

    int deleteBefore(Instant when);

    void deleteAll(UUID accountId);
}
