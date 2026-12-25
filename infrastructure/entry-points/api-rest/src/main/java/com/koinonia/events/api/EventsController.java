package com.koinonia.events.api;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.usecase.ListUpcomingEventsUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
class EventsController {
    private final ListUpcomingEventsUseCase listUpcomingEvents;

    EventsController(ListUpcomingEventsUseCase listUpcomingEvents) {
        this.listUpcomingEvents = listUpcomingEvents;
    }

    /** Open to anyone. Community events are added only for verified accounts. */
    @GetMapping
    List<EventResponse> upcoming(Principal principal) {
        return listUpcomingEvents.list(principal == null ? null : principal.getName()).stream()
                .map(EventResponse::of)
                .toList();
    }

    record EventResponse(UUID id, String title, String description, Instant startsAt, Instant endsAt, String place,
                         String audience) {
        static EventResponse of(ChurchEvent event) {
            return new EventResponse(event.id(), event.title(), event.description(), event.startsAt(), event.endsAt(),
                    event.place(), event.audience().name());
        }
    }
}
