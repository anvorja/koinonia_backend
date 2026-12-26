package com.koinonia.notices.model.gateways;

import com.koinonia.notices.model.Notice;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Notices that still have to reach the phones. Each one enters with the notice, in the same transaction. */
public interface PushQueue {
    /**
     * Takes one that is not read yet, the urgent ones first. It comes back by itself later, and later each time,
     * unless it is finished: a server that stops halfway loses nothing.
     *
     * @param since the older ones no longer help anybody
     */
    Optional<Notice> take(Instant now, Instant since, int maxAttempts);

    void finish(UUID noticeId);
}
