package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.Scope;
import com.koinonia.access.usecase.AcceptInvitationUseCase;
import com.koinonia.access.usecase.CloseOwnAccountUseCase;
import com.koinonia.access.usecase.EndSessionsUseCase;
import com.koinonia.access.usecase.FindScopesUseCase;
import com.koinonia.access.usecase.RenameAccountUseCase;
import com.koinonia.access.usecase.ResolveAccountUseCase;
import com.koinonia.access.usecase.ResolveRolesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own account. The principal name is always the subject of the identity provider. */
@RestController
@RequestMapping("/api/v1/me")
class MeController {
    private final ResolveAccountUseCase resolveAccount;
    private final RenameAccountUseCase renameAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final AcceptInvitationUseCase acceptInvitation;
    private final FindScopesUseCase findScopes;
    private final CloseOwnAccountUseCase closeOwnAccount;
    private final EndSessionsUseCase endSessions;

    MeController(ResolveAccountUseCase resolveAccount, RenameAccountUseCase renameAccount,
                 ResolveRolesUseCase resolveRoles, AcceptInvitationUseCase acceptInvitation,
                 FindScopesUseCase findScopes, CloseOwnAccountUseCase closeOwnAccount,
                 EndSessionsUseCase endSessions) {
        this.resolveAccount = resolveAccount;
        this.renameAccount = renameAccount;
        this.resolveRoles = resolveRoles;
        this.acceptInvitation = acceptInvitation;
        this.findScopes = findScopes;
        this.closeOwnAccount = closeOwnAccount;
        this.endSessions = endSessions;
    }

    @GetMapping
    MeResponse me(Principal principal) {
        return answer(resolveAccount.resolve(principal.getName()));
    }

    @PatchMapping("/profile")
    MeResponse updateProfile(Principal principal, @Valid @RequestBody UpdateProfileRequest request) {
        return answer(renameAccount.rename(principal.getName(), request.displayName()));
    }

    @PostMapping("/invitation")
    MeResponse acceptInvitation(Principal principal, @Valid @RequestBody AcceptInvitationRequest request) {
        return answer(acceptInvitation.accept(principal.getName(), request.code()));
    }

    /** The app asks for it before changing the password: whoever knew the old one is out everywhere. */
    @PostMapping("/sessions/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void endSessions(Principal principal) {
        endSessions.endAll(principal.getName());
    }

    @PostMapping("/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @RequestBody ClosureRequest request) {
        closeOwnAccount.close(principal.getName(), request.word());
    }

    @DeleteMapping("/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void recover(Principal principal) {
        closeOwnAccount.recover(principal.getName());
    }

    private MeResponse answer(Account account) {
        final AccountRoles caller = resolveRoles.ofCaller(account);
        return MeResponse.of(caller, findScopes.of(caller.responsibilities()));
    }

    /** @param word that confirms it */
    record ClosureRequest(String word) {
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
     * @param responsibilities groups, ministries and sectors the caller leads
     * @param grantableRoles roles the caller may give or remove; the apps use it to show or hide the role screen,
     *                       and every request is checked again on the server
     * @param verifiesPeople whether the caller may invite people and verify them
     * @param suspendsPeople whether the caller may suspend accounts
     * @param closesAccounts whether the caller may delete accounts
     * @param attendsReports whether the caller may read and attend what people report
     * @param reviewsPrayers whether the caller reads the prayer requests before the community
     * @param approvesGroups whether the caller decides which groups are of the church
     * @param seesCoverage whether the caller sees where groups are missing, in their sector or in all the city
     * @param seesWholeCity whether the caller says which areas each sector has
     * @param seesDistribution whether the caller sees how many people live in each comuna
     * @param organizesService whether the caller asks for people to serve, in the ministries they lead or in all
     * @param clearsVolunteers whether the caller lets people do delicate tasks, in any ministry
     * @param welcomesPeople whether the caller accompanies who is new
     * @param caresAtHome whether the caller arranges the visits to who needs help at home
     * @param attendsNeeds whether the caller decides who receives what others give
     * @param editsAgenda whether the caller may publish in the agenda
     * @param editsChurch whether the caller says when the office attends and what the church says about itself
     * @param writesWelcome whether the caller may prepare the texts of the first steps
     * @param approvesWelcome whether the caller may publish those texts
     * @param secondFactorNeeded whether some of the roles wait until the person signs in with a second factor
     */
    record MeResponse(String displayName, String code, String verification, boolean communityAccess,
                      Set<Role> roles, List<Responsibility> responsibilities, Set<Role> grantableRoles,
                      boolean verifiesPeople, boolean suspendsPeople, boolean closesAccounts,
                      boolean attendsReports, boolean reviewsPrayers,
                      boolean approvesGroups, boolean seesCoverage, boolean seesWholeCity,
                      boolean seesDistribution,
                      boolean organizesService, boolean clearsVolunteers,
                      boolean welcomesPeople, boolean caresAtHome, boolean attendsNeeds,
                      boolean editsAgenda, boolean editsChurch, boolean writesWelcome,
                      boolean approvesWelcome, boolean secondFactorNeeded) {
        static MeResponse of(AccountRoles caller, Map<UUID, Scope> scopes) {
            final Account account = caller.account();
            return new MeResponse(account.displayName(), account.code(), account.verification().name(),
                    caller.canUseCommunity(), caller.held(), caller.responsibilities().stream()
                            // One that closed a moment ago is no longer there.
                            .filter(given -> scopes.containsKey(given.scopeId()))
                            .map(given -> new Responsibility(given.role(), given.scopeId(),
                                    scopes.get(given.scopeId()).name())).toList(),
                    caller.grantable(), caller.verifiesPeople(), caller.suspendsPeople(), caller.closesAccounts(),
                    caller.attendsReports(), caller.reviewsPrayers(), caller.approvesGroups(),
                    caller.seesCoverage(), caller.seesWholeCity(), caller.seesDistribution(),
                    caller.organizesService(), caller.clearsVolunteers(), caller.welcomesPeople(),
                    caller.caresAtHome(), caller.attendsNeeds(), caller.editsAgenda(),
                    caller.editsChurch(), caller.writesWelcome(), caller.approvesWelcome(), caller.needsSecondFactor());
        }
    }

    record Responsibility(Role role, UUID scopeId, String scopeName) {
    }
}
