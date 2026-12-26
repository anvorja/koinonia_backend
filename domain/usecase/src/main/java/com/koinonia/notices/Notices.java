package com.koinonia.notices;

import java.util.Collection;
import java.util.UUID;

/** Public API of the notices module: tells people that something waits for them. */
public interface Notices {
    /** In the current transaction, if there is one: without the change there is no notice. */
    void send(NoticeKind kind, Collection<UUID> accountIds);
}
