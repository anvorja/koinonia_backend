package com.koinonia.notices.model;

import com.koinonia.notices.NoticeKind;
import java.time.Instant;
import java.util.UUID;

/** @param readAt {@code null} until the person opens the list */
public record Notice(UUID id, UUID accountId, NoticeKind kind, Instant createdAt, Instant readAt) {
    public static Notice send(UUID accountId, NoticeKind kind, Instant now) {
        return new Notice(UUID.randomUUID(), accountId, kind, now, null);
    }

    public boolean isRead() {
        return readAt != null;
    }
}
