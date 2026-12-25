package com.koinonia.events.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public class ListUpcomingEventsUseCase {
    static final int MAX_EVENTS = 50;

    private final ChurchEventRepository events;
    private final CommunityAccess communityAccess;
    private final Clock clock;

    public ListUpcomingEventsUseCase(ChurchEventRepository events, CommunityAccess communityAccess, Clock clock) {
        this.events = events;
        this.communityAccess = communityAccess;
        this.clock = clock;
    }

    /**
     * @param subject       identity of the caller, or {@code null} for an anonymous visitor
     * @param withCancelled only for an application that says which ones were cancelled
     */
    public List<ChurchEvent> list(String subject, boolean withCancelled) {
        final Set<EventAudience> audiences = communityAccess.isGranted(subject)
                ? EnumSet.allOf(EventAudience.class)
                : EnumSet.of(EventAudience.PUBLIC);
        final Set<EventStatus> statuses = withCancelled
                ? EnumSet.of(EventStatus.PUBLISHED, EventStatus.CANCELLED)
                : EnumSet.of(EventStatus.PUBLISHED);
        return events.findNotEnded(clock.instant(), audiences, statuses, MAX_EVENTS);
    }
}
