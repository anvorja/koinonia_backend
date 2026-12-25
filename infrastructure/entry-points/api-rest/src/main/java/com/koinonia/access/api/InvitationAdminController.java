package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.Invitation;
import com.koinonia.access.usecase.ManageInvitationsUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/invitations")
class InvitationAdminController {
    private final ManageInvitationsUseCase invitations;

    InvitationAdminController(ManageInvitationsUseCase invitations) {
        this.invitations = invitations;
    }

    @GetMapping
    List<InvitationResponse> latest(Principal principal) {
        return invitations.latest(principal.getName()).stream().map(InvitationResponse::of).toList();
    }

    /** The answer carries the code, which cannot be read again later. */
    @PostMapping
    ResponseEntity<CreatedResponse> create(Principal principal, @Valid @RequestBody CreateRequest request) {
        final ManageInvitationsUseCase.Created created = invitations.create(principal.getName(), request.invitee());
        final Invitation invitation = created.invitation();
        return ResponseEntity.created(URI.create("/api/v1/admin/invitations/" + invitation.id()))
                .cacheControl(CacheControl.noStore())
                .body(new CreatedResponse(invitation.id(), invitation.invitee(), created.code().formatted(),
                        invitation.expiresAt()));
    }

    @DeleteMapping("/{invitationId}")
    ResponseEntity<Void> cancel(Principal principal, @PathVariable UUID invitationId) {
        invitations.cancel(principal.getName(), invitationId);
        return ResponseEntity.noContent().build();
    }

    record CreateRequest(
            @NotBlank(message = "Escribe para quién es la invitación.")
            @Size(max = Invitation.INVITEE_MAX, message = "Usa máximo {max} caracteres.")
            String invitee) {
    }

    record CreatedResponse(UUID id, String invitee, String code, Instant expiresAt) {
    }

    record PersonResponse(String displayName, String code) {
        static PersonResponse of(Account account) {
            return account == null ? null : new PersonResponse(account.displayName(), account.code());
        }
    }

    record InvitationResponse(UUID id, String invitee, Invitation.Status status, Instant expiresAt,
                              PersonResponse createdBy, PersonResponse usedBy) {
        static InvitationResponse of(ManageInvitationsUseCase.Listed listed) {
            final Invitation invitation = listed.invitation();
            return new InvitationResponse(invitation.id(), invitation.invitee(), listed.status(),
                    invitation.expiresAt(), PersonResponse.of(listed.createdBy()), PersonResponse.of(listed.usedBy()));
        }
    }
}
