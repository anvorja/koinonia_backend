package com.koinonia.events.api;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.usecase.ListUpcomingEventsUseCase;
import com.koinonia.events.usecase.SignUpForEventsUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
class EventsController {
    private final ListUpcomingEventsUseCase listUpcomingEvents;
    private final SignUpForEventsUseCase signUpForEvents;

    EventsController(ListUpcomingEventsUseCase listUpcomingEvents, SignUpForEventsUseCase signUpForEvents) {
        this.listUpcomingEvents = listUpcomingEvents;
        this.signUpForEvents = signUpForEvents;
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

    /** Those of the caller, apart from the agenda: that one is the same for everyone. */
    @GetMapping("/sign-ups")
    OwnSignUpsResponse own(Principal principal) {
        final SignUpForEventsUseCase.Own own = signUpForEvents.own(principal.getName());
        return new OwnSignUpsResponse(own.events(), own.need());
    }

    @PutMapping("/{id}/sign-up")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signUp(Principal principal, @PathVariable UUID id) {
        signUpForEvents.signUp(principal.getName(), id);
    }

    @DeleteMapping("/{id}/sign-up")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(Principal principal, @PathVariable UUID id) {
        signUpForEvents.leave(principal.getName(), id);
    }

    /** @param need what the caller has to do before signing up; {@code null} when nothing */
    record OwnSignUpsResponse(List<UUID> events, SignUpForEventsUseCase.Need need) {
    }

    /**
     * @param open  people may sign up now
     * @param spots how many places are left; {@code null} when there is no limit
     */
    record EventResponse(UUID id, String title, String description, Instant startsAt, Instant endsAt, String place,
                         String audience, boolean cancelled, boolean open, Integer spots) {
        static EventResponse of(ListUpcomingEventsUseCase.Upcoming upcoming) {
            final ChurchEvent event = upcoming.event();
            final EventDetails details = event.details();
            return new EventResponse(event.id(), details.title(), details.description(), event.startsAt(),
                    event.endsAt(), details.place(), details.audience().name(),
                    event.status() == EventStatus.CANCELLED, upcoming.open(), upcoming.spots());
        }
    }
}
