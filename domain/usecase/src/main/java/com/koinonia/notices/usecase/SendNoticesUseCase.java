package com.koinonia.notices.usecase;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.NoticeRepository;
import com.koinonia.notices.model.gateways.SilencedTopicRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public class SendNoticesUseCase implements Notices {
    static final Duration KEPT = Duration.ofDays(90);

    private final NoticeRepository notices;
    private final SilencedTopicRepository silenced;
    private final Clock clock;

    public SendNoticesUseCase(NoticeRepository notices, SilencedTopicRepository silenced, Clock clock) {
        this.notices = notices;
        this.silenced = silenced;
        this.clock = clock;
    }

    @Override
    public void send(NoticeKind kind, Collection<UUID> accountIds) {
        final Instant now = clock.instant();
        notices.add(accountIds.stream().distinct().map(account -> Notice.send(account, kind, now)).toList(),
                kind.topic().map(topic -> silenced.whoSilenced(topic, accountIds)).orElse(Set.of()));
    }

    /** @return how many were deleted */
    public int forgetOld() {
        return notices.deleteBefore(clock.instant().minus(KEPT));
    }
}
