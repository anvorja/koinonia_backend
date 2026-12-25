package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.usecase.RenameAccountUseCase;
import com.koinonia.access.usecase.ResolveAccountUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own account. The principal name is always the subject of the identity provider. */
@RestController
@RequestMapping("/api/v1/me")
class MeController {
    private final ResolveAccountUseCase resolveAccount;
    private final RenameAccountUseCase renameAccount;

    MeController(ResolveAccountUseCase resolveAccount, RenameAccountUseCase renameAccount) {
        this.resolveAccount = resolveAccount;
        this.renameAccount = renameAccount;
    }

    @GetMapping
    MeResponse me(Principal principal) {
        return MeResponse.of(resolveAccount.resolve(principal.getName()));
    }

    @PatchMapping("/profile")
    MeResponse updateProfile(Principal principal, @Valid @RequestBody UpdateProfileRequest request) {
        return MeResponse.of(renameAccount.rename(principal.getName(), request.displayName()));
    }

    record UpdateProfileRequest(
            @NotBlank(message = "Escribe cómo quieres que te llamemos.")
            @Size(max = Account.DISPLAY_NAME_MAX, message = "Usa máximo {max} caracteres.")
            String displayName) {
    }

    record MeResponse(String displayName, String verification, boolean communityAccess) {
        static MeResponse of(Account account) {
            return new MeResponse(account.displayName(), account.verification().name(), account.canUseCommunity());
        }
    }
}
