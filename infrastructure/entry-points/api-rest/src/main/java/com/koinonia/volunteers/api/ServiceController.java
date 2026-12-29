package com.koinonia.volunteers.api;

import com.koinonia.access.Identity;
import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.usecase.EnterServiceUseCase;
import com.koinonia.volunteers.usecase.OfferServiceUseCase;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Where someone may serve in the church. */
@RestController
@RequestMapping("/api/v1/community/services")
class ServiceController {
    private final OfferServiceUseCase offerService;

    ServiceController(OfferServiceUseCase offerService) {
        this.offerService = offerService;
    }

    @GetMapping
    BoardResponse board(Principal principal) {
        final OfferServiceUseCase.Board board = offerService.board(principal.getName());
        return new BoardResponse(board.services().stream().map(CardResponse::of).toList(),
                board.cleared().stream().map(OwnClearance::of).toList(), board.need());
    }

    @PostMapping("/{id}/candidacy")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offer(Principal principal, @PathVariable UUID id, @RequestBody OfferBody body) {
        offerService.offer(principal.getName(), id, body.message());
    }

    @DeleteMapping("/{id}/candidacy")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(Principal principal, @PathVariable UUID id) {
        offerService.leave(principal.getName(), id);
    }

    record OfferBody(String message) {
    }

    /** @param cleared delicate tasks that the reader may do, with what the church wrote about them */
    record BoardResponse(List<CardResponse> services, List<OwnClearance> cleared, EnterServiceUseCase.Need need) {
    }

    record OwnClearance(Risk risk, LocalDate until, String basis) {
        static OwnClearance of(Clearance clearance) {
            return new OwnClearance(clearance.risk(), clearance.until(), clearance.basis());
        }
    }

    /**
     * @param ended    the ministry closed or cancelled it
     * @param endedWhy why it was cancelled; {@code null} when it was not
     * @param chat     only for who was accepted
     */
    record CardResponse(UUID id, String ministry, List<String> leaders, Risk risk, String title, String tasks,
                        String needs, String schedule, String place, int capacity, int spots, LocalDate until,
                        boolean receives, Opportunity.Status ended, String endedWhy, Candidacy.Status status,
                        boolean leading, boolean cleared, String chat) {
        static CardResponse of(OfferServiceUseCase.Card card) {
            final Opportunity opportunity = card.opportunity();
            final Opportunity.Details details = opportunity.details();
            return new CardResponse(opportunity.id(), card.ministry(),
                    card.leaders().stream().map(Identity::displayName).toList(), opportunity.risk(), details.title(),
                    details.tasks(), details.needs(), details.schedule(), details.place(), details.capacity(),
                    card.spots(), details.until(), card.receives(), opportunity.isOpen() ? null : opportunity.status(),
                    opportunity.endedWhy(), card.status(), card.leading(), card.cleared(), card.chat());
        }
    }
}
