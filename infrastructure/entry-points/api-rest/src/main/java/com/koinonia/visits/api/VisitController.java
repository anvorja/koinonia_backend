package com.koinonia.visits.api;

import com.koinonia.visits.model.VisitStatus;
import com.koinonia.visits.usecase.ManageVisitsUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For who wants to be visited, and for who goes. */
@RestController
@RequestMapping("/api/v1/me")
class VisitController {
    private final ManageVisitsUseCase manageVisits;

    VisitController(ManageVisitsUseCase manageVisits) {
        this.manageVisits = manageVisits;
    }

    @GetMapping("/visit")
    OwnResponse own(Principal principal) {
        return new OwnResponse(manageVisits.own(principal.getName())
                .map(own -> new RequestedResponse(own.visit().status(), own.visitor(), own.visit().createdAt()))
                .orElse(null));
    }

    @PostMapping("/visit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal) {
        manageVisits.ask(principal.getName());
    }

    @DeleteMapping("/visit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal) {
        manageVisits.withdraw(principal.getName());
    }

    @GetMapping("/assigned-visits")
    List<VisitResponse> assigned(Principal principal) {
        return manageVisits.assigned(principal.getName()).stream().map(VisitResponse::of).toList();
    }

    @GetMapping("/assigned-visits/{id}/address")
    ResponseEntity<AddressResponse> address(Principal principal, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(AddressResponse.of(manageVisits.readAssigned(principal.getName(), id)));
    }

    @PostMapping("/assigned-visits/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void finish(Principal principal, @PathVariable UUID id) {
        manageVisits.finish(principal.getName(), id);
    }

    /** @param visit {@code null} when there is none open */
    record OwnResponse(RequestedResponse visit) {
    }

    record RequestedResponse(VisitStatus status, String visitor, Instant createdAt) {
    }
}
