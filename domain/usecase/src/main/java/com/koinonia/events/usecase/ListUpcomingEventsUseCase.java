package com.koinonia.events.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.events.model.gateways.SignUpRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ListUpcomingEventsUseCase {
    static final int MAX_EVENTS = 50;

    private final ChurchEventRepository events;
    private final SignUpRepository signUps;
    private final CommunityAccess communityAccess;
    private final Clock clock;

    public ListUpcomingEventsUseCase(ChurchEventRepository events, SignUpRepository signUps,
                                     CommunityAccess communityAccess, Clock clock) {
        this.events = events;
        this.signUps = signUps;
        this.communityAccess = communityAccess;
        this.clock = clock;
    }

    /**
     * @param subject       identity of the caller, or {@code null} for an anonymous visitor
     * @param withCancelled only for an application that says which ones were cancelled
     */
    public List<Upcoming> list(String subject, boolean withCancelled) {
        final Set<EventAudience> audiences = communityAccess.isGranted(subject)
                ? EnumSet.allOf(EventAudience.class)
                : EnumSet.of(EventAudience.PUBLIC);
        final Set<EventStatus> statuses = withCancelled
                ? EnumSet.of(EventStatus.PUBLISHED, EventStatus.CANCELLED)
                : EnumSet.of(EventStatus.PUBLISHED);
        final Instant now = clock.instant();
        final List<ChurchEvent> found = events.findNotEnded(now, audiences, statuses, MAX_EVENTS);
        final Map<UUID, Integer> taken = signUps.count(found.stream().filter(each -> each.takesSignUps(now))
                .map(ChurchEvent::id).toList());
        return found.stream().map(each -> new Upcoming(each, each.takesSignUps(now),
                each.spots(taken.getOrDefault(each.id(), 0)))).toList();
    }

    /** @param spots {@code null} when anyone fits */
    public record Upcoming(ChurchEvent event, boolean open, Integer spots) {
    }
}
