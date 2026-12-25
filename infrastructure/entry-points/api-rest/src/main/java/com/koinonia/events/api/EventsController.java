package com.koinonia.events.api;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.usecase.ListUpcomingEventsUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
class EventsController {
    private final ListUpcomingEventsUseCase listUpcomingEvents;

    EventsController(ListUpcomingEventsUseCase listUpcomingEvents) {
        this.listUpcomingEvents = listUpcomingEvents;
    }

    /**
     * Open to anyone. Community events are added only for verified accounts.
     *
     * @param cancelled an application asks for them only if it tells people that they were cancelled
     */
    @GetMapping
    List<EventResponse> upcoming(Principal principal, @RequestParam(defaultValue = "false") boolean cancelled) {
        return listUpcomingEvents.list(principal == null ? null : principal.getName(), cancelled).stream()
                .map(EventResponse::of)
                .toList();
    }

    record EventResponse(UUID id, String title, String description, Instant startsAt, Instant endsAt, String place,
                         String audience, boolean cancelled) {
        static EventResponse of(ChurchEvent event) {
            final EventDetails details = event.details();
            return new EventResponse(event.id(), details.title(), details.description(), event.startsAt(),
                    event.endsAt(), details.place(), details.audience().name(),
                    event.status() == EventStatus.CANCELLED);
        }
    }
}
