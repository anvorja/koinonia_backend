package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.usecase.RenameAccountUseCase;
import com.koinonia.access.usecase.ResolveAccountUseCase;
import com.koinonia.access.usecase.ResolveRolesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Set;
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
    private final ResolveRolesUseCase resolveRoles;

    MeController(ResolveAccountUseCase resolveAccount, RenameAccountUseCase renameAccount,
                 ResolveRolesUseCase resolveRoles) {
        this.resolveAccount = resolveAccount;
        this.renameAccount = renameAccount;
        this.resolveRoles = resolveRoles;
    }

    @GetMapping
    MeResponse me(Principal principal) {
        return MeResponse.of(resolveRoles.of(resolveAccount.resolve(principal.getName())));
    }

    @PatchMapping("/profile")
    MeResponse updateProfile(Principal principal, @Valid @RequestBody UpdateProfileRequest request) {
        return MeResponse.of(resolveRoles.of(renameAccount.rename(principal.getName(), request.displayName())));
    }

    record UpdateProfileRequest(
            @NotBlank(message = "Escribe cómo quieres que te llamemos.")
            @Size(max = Account.DISPLAY_NAME_MAX, message = "Usa máximo {max} caracteres.")
            String displayName) {
    }

    /**
     * @param grantableRoles roles the caller may give or remove; the apps use it to show or hide the role screen,
     *                       and every request is checked again on the server
     */
    record MeResponse(String displayName, String code, String verification, boolean communityAccess,
                      Set<Role> roles, Set<Role> grantableRoles) {
        static MeResponse of(AccountRoles caller) {
            final Account account = caller.account();
            return new MeResponse(account.displayName(), account.code(), account.verification().name(),
                    account.canUseCommunity(), caller.effective(), caller.grantable());
        }
    }
}
