package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.usecase.FindScopesUseCase;
import com.koinonia.access.usecase.ManageScopesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Groups, ministries and sectors: managing them, and the one each leader has in charge. */
@RestController
@RequestMapping("/api/v1")
class ScopeController {
    private final ManageScopesUseCase manageScopes;
    private final FindScopesUseCase findScopes;

    ScopeController(ManageScopesUseCase manageScopes, FindScopesUseCase findScopes) {
        this.manageScopes = manageScopes;
        this.findScopes = findScopes;
    }

    @GetMapping("/scopes/{id}")
    ScopeResponse find(Principal principal, @PathVariable UUID id) {
        return ScopeResponse.of(findScopes.find(principal.getName(), id));
    }

    @GetMapping("/admin/scopes")
    List<ScopeResponse> list(Principal principal) {
        return manageScopes.list(principal.getName()).stream().map(ScopeResponse::of).toList();
    }

    @PostMapping("/admin/scopes")
    ResponseEntity<ScopeResponse> create(Principal principal, @Valid @RequestBody CreateScopeRequest request) {
        final Scope created = manageScopes.create(principal.getName(), request.kind(), request.name());
        return ResponseEntity.created(URI.create("/api/v1/scopes/" + created.id()))
                .body(ScopeResponse.of(new FindScopesUseCase.Led(created, List.of())));
    }

    @PatchMapping("/admin/scopes/{id}")
    ResponseEntity<Void> rename(Principal principal, @PathVariable UUID id,
                                @Valid @RequestBody RenameScopeRequest request) {
        manageScopes.rename(principal.getName(), id, request.name());
        return ResponseEntity.noContent().build();
    }

    /** Closes it. The record stays, and those who led it lose that role. */
    @DeleteMapping("/admin/scopes/{id}")
    ResponseEntity<Void> close(Principal principal, @PathVariable UUID id) {
        manageScopes.close(principal.getName(), id);
        return ResponseEntity.noContent().build();
    }

    record CreateScopeRequest(@NotNull(message = "Elige qué quieres crear.") ScopeKind kind,
                              @NotBlank(message = "Escribe un nombre.") String name) {
    }

    record RenameScopeRequest(@NotBlank(message = "Escribe un nombre.") String name) {
    }

    record ScopeResponse(UUID id, ScopeKind kind, String name, List<LeaderResponse> leaders) {
        static ScopeResponse of(FindScopesUseCase.Led found) {
            return new ScopeResponse(found.scope().id(), found.scope().kind(), found.scope().name(),
                    found.leaders().stream().map(LeaderResponse::of).toList());
        }
    }

    record LeaderResponse(String displayName, String code) {
        static LeaderResponse of(Account account) {
            return new LeaderResponse(account.displayName(), account.code());
        }
    }
}
