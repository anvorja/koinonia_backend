package com.koinonia.trips.api;

import com.koinonia.events.Agenda;
import com.koinonia.trips.model.Seat;
import com.koinonia.trips.model.Trip;
import com.koinonia.trips.usecase.DriveTripUseCase;
import com.koinonia.trips.usecase.EnterTripUseCase;
import com.koinonia.trips.usecase.TakeTripUseCase;
import java.security.Principal;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Going together to the events of the church. */
@RestController
@RequestMapping("/api/v1/community/trips")
class TripController {
    private final TakeTripUseCase takeTrip;
    private final DriveTripUseCase driveTrip;

    TripController(TakeTripUseCase takeTrip, DriveTripUseCase driveTrip) {
        this.takeTrip = takeTrip;
        this.driveTrip = driveTrip;
    }

    @GetMapping
    BoardResponse board(Principal principal) {
        final TakeTripUseCase.Board board = takeTrip.board(principal.getName());
        return new BoardResponse(board.trips().stream().map(TripResponse::of).toList(), board.events(),
                board.driving(), board.need());
    }

    @PostMapping("/{id}/seat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @PathVariable UUID id, @RequestBody SeatBody body) {
        takeTrip.ask(principal.getName(), id, body.places() == null ? 0 : body.places(), body.phone(),
                body.message());
    }

    @DeleteMapping("/{id}/seat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(Principal principal, @PathVariable UUID id) {
        takeTrip.leave(principal.getName(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedResponse publish(Principal principal, @RequestBody TripBody body) {
        return new CreatedResponse(driveTrip.publish(principal.getName(), body.eventId(), body.plan()));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody TripBody body) {
        driveTrip.edit(principal.getName(), id, body.plan(), body.version() == null ? 0 : body.version());
    }

    @PostMapping("/{id}/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody EndBody body) {
        driveTrip.close(principal.getName(), id, body.version());
    }

    @PostMapping("/{id}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal, @PathVariable UUID id, @RequestBody EndBody body) {
        driveTrip.cancel(principal.getName(), id, body.reason(), body.version());
    }

    @GetMapping("/{id}/people")
    List<PassengerResponse> people(Principal principal, @PathVariable UUID id) {
        return driveTrip.people(principal.getName(), id).stream().map(PassengerResponse::of).toList();
    }

    @PostMapping("/{id}/people/{accountId}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId,
                @RequestBody AnswerBody body) {
        driveTrip.answer(principal.getName(), id, accountId, body.accepted());
    }

    @DeleteMapping("/{id}/people/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId) {
        driveTrip.dismiss(principal.getName(), id, accountId);
    }

    record SeatBody(Integer places, String phone, String message) {
    }

    /** @param leavesAt in the time of the church, without zone. The event is only read when it is published */
    record TripBody(UUID eventId, String sector, LocalDateTime leavesAt, Integer seats, String note, String meeting,
                    String car, String phone, String chat, Integer version) {
        Trip.Plan plan() {
            return new Trip.Plan(sector, leavesAt, seats == null ? 0 : seats, note, meeting, car, phone, chat);
        }
    }

    record EndBody(String reason, int version) {
    }

    record AnswerBody(boolean accepted) {
    }

    record CreatedResponse(UUID id) {
    }

    /** @param events where the reader may take people; empty when they do not drive */
    record BoardResponse(List<TripResponse> trips, List<Agenda.Meeting> events, boolean driving,
                         EnterTripUseCase.Need need) {
    }

    /**
     * @param places how many the reader asked for; {@code null} when they did not
     * @param inside only for who drives and who was confirmed; {@code null} for the others and once it ended
     */
    record TripResponse(UUID id, String driver, String event, Instant eventStartsAt, String sector, Instant leavesAt,
                        int seats, int spots, String note, boolean receives, Trip.Status ended, String endedWhy,
                        Seat.Status status, Integer places, boolean own, int waiting, Inside inside, int version) {
        static TripResponse of(TakeTripUseCase.Card card) {
            final Trip trip = card.trip();
            final Trip.Plan plan = trip.plan();
            return new TripResponse(trip.id(), card.driver(), trip.destination().title(),
                    trip.destination().startsAt(), plan.sector(), trip.leavesAt(), plan.seats(), card.spots(),
                    plan.note(), card.receives(), trip.isOpen() ? null : trip.status(), trip.endedWhy(),
                    card.mine() == null ? null : card.mine().status(),
                    card.mine() == null ? null : card.mine().places(), card.own(), card.waiting(),
                    card.inside() && trip.isOpen()
                            ? new Inside(plan.meeting(), plan.car(), plan.phone(), plan.chat()) : null,
                    trip.version());
        }
    }

    record Inside(String meeting, String car, String phone, String chat) {
    }

    record PassengerResponse(UUID accountId, String name, String code, int places, Seat.Status status, String message,
                             String phone) {
        static PassengerResponse of(DriveTripUseCase.Passenger passenger) {
            final Seat seat = passenger.seat();
            return new PassengerResponse(seat.accountId(), passenger.identity().displayName(),
                    passenger.identity().code(), seat.places(), seat.status(), seat.message(), passenger.phone());
        }
    }
}
