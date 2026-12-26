package com.koinonia.visits.api;

import com.koinonia.visits.usecase.ManageVisitsUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The office decides who goes. */
@RestController
@RequestMapping("/api/v1/admin/visits")
class VisitAdminController {
    private final ManageVisitsUseCase manageVisits;

    VisitAdminController(ManageVisitsUseCase manageVisits) {
        this.manageVisits = manageVisits;
    }

    @GetMapping
    List<VisitResponse> list(Principal principal) {
        return manageVisits.list(principal.getName()).stream().map(VisitResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void open(Principal principal, @Valid @RequestBody OpenBody body) {
        manageVisits.openFor(principal.getName(), body.recordId());
    }

    @GetMapping("/{id}/address")
    ResponseEntity<AddressResponse> address(Principal principal, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(AddressResponse.of(manageVisits.read(principal.getName(), id)));
    }

    @PutMapping("/{id}/visitor")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assign(Principal principal, @PathVariable UUID id, @RequestBody VisitorBody body) {
        manageVisits.assign(principal.getName(), id, body.code(), body.version());
    }

    @PostMapping("/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody EndBody body) {
        manageVisits.close(principal.getName(), id, body.done(), body.version());
    }

    record OpenBody(@NotNull(message = "Elige a la persona.") UUID recordId) {
    }

    record VisitorBody(String code, int version) {
    }

    /** @param done {@code false} when it will not happen */
    record EndBody(boolean done, int version) {
    }
}
