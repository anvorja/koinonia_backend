package com.koinonia.notices.usecase;

import com.koinonia.access.People;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.NoticeRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Each person reads only their own. */
public class ReadNoticesUseCase {
    static final int SHOWN = 50;

    private final People people;
    private final NoticeRepository notices;
    private final Clock clock;

    public ReadNoticesUseCase(People people, NoticeRepository notices, Clock clock) {
        this.people = people;
        this.notices = notices;
        this.clock = clock;
    }

    public Inbox view(String subject) {
        final UUID caller = people.caller(subject).id();
        return new Inbox(notices.countUnread(caller), notices.findByAccount(caller, SHOWN));
    }

    public void markRead(String subject, Instant until) {
        notices.markRead(people.caller(subject).id(), until, clock.instant());
    }

    public record Inbox(int unread, List<Notice> notices) {
    }
}
