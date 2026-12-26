package com.koinonia.notices.usecase;

import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.DeviceRepository;
import com.koinonia.notices.model.gateways.PushQueue;
import com.koinonia.notices.model.gateways.PushSender;
import com.koinonia.notices.model.gateways.PushSender.Outcome;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Takes the notices to the phones, outside the transaction that wrote them. One may arrive twice, never be lost: the
 * phone shows the second in the place of the first.
 */
public class DeliverNoticesUseCase {
    static final Duration USEFUL = Duration.ofHours(1);
    static final int MAX_ATTEMPTS = 6;
    private static final int AT_ONCE = 50;

    private final PushQueue queue;
    private final DeviceRepository devices;
    private final PushSender push;
    private final Clock clock;

    public DeliverNoticesUseCase(PushQueue queue, DeviceRepository devices, PushSender push, Clock clock) {
        this.queue = queue;
        this.devices = devices;
        this.push = push;
        this.clock = clock;
    }

    /** Stops as soon as the service does not answer: insisting would only add waiting. */
    public void deliver() {
        if (!push.isEnabled()) {
            return;
        }
        for (int sent = 0; sent < AT_ONCE; sent++) {
            final Instant now = clock.instant();
            final Optional<Notice> notice = queue.take(now, now.minus(USEFUL), MAX_ATTEMPTS);
            if (notice.isEmpty() || !deliver(notice.get())) {
                return;
            }
        }
    }

    private boolean deliver(Notice notice) {
        final Set<Outcome> outcomes = EnumSet.noneOf(Outcome.class);
        for (final String token : devices.findTokens(notice.accountId())) {
            final Outcome outcome = push.send(token, notice);
            outcomes.add(outcome);
            if (outcome == Outcome.GONE) {
                devices.forget(token);
            } else if (outcome == Outcome.UNAVAILABLE) {
                return false;
            }
        }
        if (!outcomes.contains(Outcome.REFUSED)) {
            queue.finish(notice.id());
        }
        return true;
    }
}
