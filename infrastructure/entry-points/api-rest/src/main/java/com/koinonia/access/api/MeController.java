package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.usecase.AcceptInvitationUseCase;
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
import org.springframework.web.bind.annotation.PostMapping;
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
    private final AcceptInvitationUseCase acceptInvitation;

    MeController(ResolveAccountUseCase resolveAccount, RenameAccountUseCase renameAccount,
                 ResolveRolesUseCase resolveRoles, AcceptInvitationUseCase acceptInvitation) {
        this.resolveAccount = resolveAccount;
        this.renameAccount = renameAccount;
        this.resolveRoles = resolveRoles;
        this.acceptInvitation = acceptInvitation;
    }

    @GetMapping
    MeResponse me(Principal principal) {
        return MeResponse.of(resolveRoles.ofCaller(resolveAccount.resolve(principal.getName())));
    }

    @PatchMapping("/profile")
    MeResponse updateProfile(Principal principal, @Valid @RequestBody UpdateProfileRequest request) {
        return MeResponse.of(resolveRoles.ofCaller(renameAccount.rename(principal.getName(), request.displayName())));
    }

    @PostMapping("/invitation")
    MeResponse acceptInvitation(Principal principal, @Valid @RequestBody AcceptInvitationRequest request) {
        return MeResponse.of(resolveRoles.ofCaller(acceptInvitation.accept(principal.getName(), request.code())));
    }

    record AcceptInvitationRequest(
            @NotBlank(message = "Escribe el código de tu invitación.")
            @Size(max = 60, message = "Ese código es demasiado largo.")
            String code) {
        @Override
        public String toString() {
            return "AcceptInvitationRequest[hidden]";
        }
    }

    record UpdateProfileRequest(
            @NotBlank(message = "Escribe cómo quieres que te llamemos.")
            @Size(max = Account.DISPLAY_NAME_MAX, message = "Usa máximo {max} caracteres.")
            String displayName) {
    }

    /**
     * @param grantableRoles roles the caller may give or remove; the apps use it to show or hide the role screen,
     *                       and every request is checked again on the server
     * @param verifiesPeople whether the caller may invite people and verify them
     * @param suspendsPeople whether the caller may suspend accounts
     * @param secondFactorNeeded whether some of the roles wait until the person signs in with a second factor
     */
    record MeResponse(String displayName, String code, String verification, boolean communityAccess,
                      Set<Role> roles, Set<Role> grantableRoles, boolean verifiesPeople, boolean suspendsPeople,
                      boolean secondFactorNeeded) {
        static MeResponse of(AccountRoles caller) {
            final Account account = caller.account();
            return new MeResponse(account.displayName(), account.code(), account.verification().name(),
                    caller.canUseCommunity(), caller.held(), caller.grantable(), caller.verifiesPeople(),
                    caller.suspendsPeople(), caller.needsSecondFactor());
        }
    }
}
