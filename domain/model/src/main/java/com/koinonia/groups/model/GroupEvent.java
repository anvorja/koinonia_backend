package com.koinonia.groups.model;

import java.time.Instant;
import java.util.UUID;

/** Who decided what about a group, without any address. It is written once. */
public record GroupEvent(UUID groupId, Kind kind, UUID by, Instant when) {
    public enum Kind {
        APPROVED,
        RETURNED,
        REJECTED,
        HOST_AGREED,
        HOST_LEFT,
        MEMBER_ACCEPTED,
        MEMBER_DECLINED,
        MEMBER_REMOVED,
        PAUSED,
        RESUMED,
        LEADER_CHANGED
    }
}
