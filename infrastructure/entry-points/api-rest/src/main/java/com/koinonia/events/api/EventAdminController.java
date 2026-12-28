package com.koinonia.events.api;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.EventStatus;
import com.koinonia.events.usecase.AttendEventsUseCase;
import com.koinonia.events.usecase.ManageEventsUseCase;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The agenda as the office sees it, with its drafts. */
@RestController
@RequestMapping("/api/v1/admin/events")
class EventAdminController {
    private final ManageEventsUseCase manageEvents;
    private final AttendEventsUseCase attendEvents;

    EventAdminController(ManageEventsUseCase manageEvents, AttendEventsUseCase attendEvents) {
        this.manageEvents = manageEvents;
        this.attendEvents = attendEvents;
    }

    @GetMapping
    List<ManagedEventResponse> list(Principal principal) {
        return manageEvents.list(principal.getName()).stream()
                .map(each -> ManagedEventResponse.of(each.event(), each.signedUp())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    List<ManagedEventResponse> create(Principal principal, @RequestBody NewEventBody body) {
        return manageEvents.create(principal.getName(), body.event().details(), body.weeks(), body.publish()).stream()
                .map(each -> ManagedEventResponse.of(each, 0)).toList();
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody EventBody body) {
        manageEvents.edit(principal.getName(), id, body.details(), body.version());
    }

    @PostMapping("/{id}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publish(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        manageEvents.publish(principal.getName(), id, body.version());
    }

    @PostMapping("/{id}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        manageEvents.cancel(principal.getName(), id, body.version());
    }

    /** Only drafts. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id, @RequestParam int version) {
        manageEvents.delete(principal.getName(), id, version);
    }

    @GetMapping("/{id}/sign-ups")
    List<GuestResponse> guests(Principal principal, @PathVariable UUID id) {
        return attendEvents.guests(principal.getName(), id).stream().map(GuestResponse::of).toList();
    }

    @PutMapping("/{id}/sign-ups/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void mark(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId,
              @RequestBody AttendanceBody body) {
        attendEvents.mark(principal.getName(), id, accountId, body.came());
    }

    /** The hours have no zone: they are those of the church. */
    record EventBody(String title, String description, String place, LocalDateTime startsAt, LocalDateTime endsAt,
                     EventAudience audience, boolean signUp, Integer capacity, int version) {
        EventDetails details() {
            return new EventDetails(title, description, place, startsAt, endsAt, audience, signUp, capacity);
        }
    }

    record NewEventBody(String title, String description, String place, LocalDateTime startsAt, LocalDateTime endsAt,
                        EventAudience audience, boolean signUp, Integer capacity, int weeks, boolean publish) {
        EventBody event() {
            return new EventBody(title, description, place, startsAt, endsAt, audience, signUp, capacity, 0);
        }
    }

    record VersionBody(int version) {
    }

    record ManagedEventResponse(UUID id, String title, String description, String place, LocalDateTime startsAt,
                                LocalDateTime endsAt, EventAudience audience, EventStatus status, int version,
                                boolean signUp, Integer capacity, int signedUp) {
        static ManagedEventResponse of(ChurchEvent event, int signedUp) {
            final EventDetails details = event.details();
            return new ManagedEventResponse(event.id(), details.title(), details.description(), details.place(),
                    details.startsAt(), details.endsAt(), details.audience(), event.status(), event.version(),
                    details.signUp(), details.capacity(), signedUp);
        }
    }

    /** @param came {@code null} when nobody wrote it down */
    record GuestResponse(UUID accountId, String name, String code, Boolean came) {
        static GuestResponse of(AttendEventsUseCase.Guest guest) {
            return new GuestResponse(guest.person().id(), guest.person().displayName(), guest.person().code(),
                    guest.came());
        }
    }

    record AttendanceBody(Boolean came) {
    }
}
