package com.koinonia.access.api;

import com.koinonia.access.model.Role;
import com.koinonia.access.usecase.HideSuperAdminsUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Only for the super administrator. */
@RestController
@RequestMapping("/api/v1/admin/super-admin-audience")
class SuperAdminAudienceController {
    private final HideSuperAdminsUseCase hideSuperAdmins;

    SuperAdminAudienceController(HideSuperAdminsUseCase hideSuperAdmins) {
        this.hideSuperAdmins = hideSuperAdmins;
    }

    @GetMapping
    AudienceResponse view(Principal principal) {
        final HideSuperAdminsUseCase.View found = hideSuperAdmins.view(principal.getName());
        return new AudienceResponse(found.roles(), found.people().stream().map(PersonResponse::of).toList());
    }

    @PutMapping
    AudienceResponse change(Principal principal, @Valid @RequestBody AudienceRequest body) {
        hideSuperAdmins.change(principal.getName(), body.roles(), body.people());
        return view(principal);
    }

    record AudienceRequest(@NotNull(message = "Indica qué roles.") Set<Role> roles,
                           @NotNull(message = "Indica qué personas.") Set<UUID> people) {
    }

    record PersonResponse(UUID id, String displayName, String code, Set<Role> roles, boolean chosen) {
        static PersonResponse of(HideSuperAdminsUseCase.Candidate each) {
            return new PersonResponse(each.account().id(), each.account().displayName(), each.account().code(),
                    each.roles(), each.chosen());
        }
    }

    record AudienceResponse(Set<Role> roles, List<PersonResponse> people) {
    }
}
