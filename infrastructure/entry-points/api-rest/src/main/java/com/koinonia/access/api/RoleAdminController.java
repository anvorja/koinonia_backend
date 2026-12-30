package com.koinonia.access.api;

import com.koinonia.access.ChurchRelations;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.usecase.ChangeRolesUseCase;
import com.koinonia.access.usecase.ChangeVerificationUseCase;
import com.koinonia.access.usecase.CloseAccountUseCase;
import com.koinonia.access.usecase.FindAccountsUseCase;
import com.koinonia.access.usecase.FindScopesUseCase;
import com.koinonia.access.usecase.RemoveAuthenticatorUseCase;
import com.koinonia.access.usecase.ResolveAccountUseCase;
import com.koinonia.access.usecase.ResolveRolesUseCase;
import com.koinonia.access.usecase.SuspendAccountUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Who has each role, and giving or removing them. Every decision belongs to the use cases. */
@RestController
@RequestMapping("/api/v1/admin/accounts")
class RoleAdminController {
    /** Days start and end with the clock of the church. */
    private static final ZoneId CHURCH_ZONE = ZoneId.of("America/Bogota");

    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final FindAccountsUseCase findAccounts;
    private final ChangeRolesUseCase changeRoles;
    private final ChangeVerificationUseCase changeVerification;
    private final SuspendAccountUseCase suspendAccount;
    private final CloseAccountUseCase closeAccount;
    private final RemoveAuthenticatorUseCase removeAuthenticator;
    private final FindScopesUseCase findScopes;
    private final ChurchRelations relations;

    RoleAdminController(ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                        FindAccountsUseCase findAccounts, ChangeRolesUseCase changeRoles,
                        ChangeVerificationUseCase changeVerification, SuspendAccountUseCase suspendAccount,
                        CloseAccountUseCase closeAccount, RemoveAuthenticatorUseCase removeAuthenticator,
                        FindScopesUseCase findScopes,
                        ChurchRelations relations) {
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.findAccounts = findAccounts;
        this.changeRoles = changeRoles;
        this.changeVerification = changeVerification;
        this.suspendAccount = suspendAccount;
        this.closeAccount = closeAccount;
        this.removeAuthenticator = removeAuthenticator;
        this.findScopes = findScopes;
        this.relations = relations;
    }

    @GetMapping
    List<AccountResponse> find(Principal principal, @RequestParam(defaultValue = "") String query) {
        final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(principal.getName()));
        final List<AccountRoles> found = findAccounts.find(caller, query);
        final Map<UUID, StatusChange> stops =
                suspendAccount.stops(caller, found.stream().map(each -> each.account().id()).toList());
        final Map<UUID, Scope> scopes =
                findScopes.of(found.stream().flatMap(each -> each.assignments().stream()).toList());
        // It tells the faith of the person: only for those who keep that data.
        final Map<UUID, String> related = caller.verifiesPeople()
                ? relations.of(found.stream().map(each -> each.account().id()).toList()) : Map.of();
        return found.stream().map(each -> AccountResponse.of(each, caller.account(), stops.get(each.account().id()),
                scopes, related.get(each.account().id()))).toList();
    }

    @PostMapping("/{accountId}/roles")
    ResponseEntity<RoleResponse> grant(Principal principal, @PathVariable UUID accountId,
                                       @Valid @RequestBody GrantRequest request) {
        final RoleAssignment granted =
                changeRoles.grant(principal.getName(), accountId, request.role(), request.scopeId(),
                        request.expiresAt());
        return ResponseEntity
                .created(URI.create("/api/v1/admin/accounts/" + accountId + "/roles/" + granted.id()))
                .body(RoleResponse.of(granted, findScopes.of(List.of(granted))));
    }

    @DeleteMapping("/{accountId}/roles/{assignmentId}")
    ResponseEntity<Void> revoke(Principal principal, @PathVariable UUID accountId, @PathVariable UUID assignmentId) {
        changeRoles.revoke(principal.getName(), accountId, assignmentId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{accountId}/verification")
    ResponseEntity<Void> verify(Principal principal, @PathVariable UUID accountId,
                                @Valid @RequestBody VerificationRequest request) {
        changeVerification.change(principal.getName(), accountId, request.verified());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{accountId}/suspension")
    ResponseEntity<Void> suspend(Principal principal, @PathVariable UUID accountId,
                                 @Valid @RequestBody SuspensionRequest request) {
        suspendAccount.suspend(principal.getName(), accountId, request.reason(),
                endOf(request.lastDay()));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{accountId}/suspension")
    ResponseEntity<Void> reactivate(Principal principal, @PathVariable UUID accountId) {
        suspendAccount.reactivate(principal.getName(), accountId);
        return ResponseEntity.noContent().build();
    }

    /** Its data is erased later, so there is time to undo it. */
    @PutMapping("/{accountId}/closure")
    ResponseEntity<Void> close(Principal principal, @PathVariable UUID accountId,
                               @Valid @RequestBody ClosureRequest request) {
        closeAccount.close(principal.getName(), accountId, request.reason(), request.code());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{accountId}/closure")
    ResponseEntity<Void> reopen(Principal principal, @PathVariable UUID accountId) {
        closeAccount.reopen(principal.getName(), accountId);
        return ResponseEntity.noContent().build();
    }

    /** For who lost their phone, after seeing in person who they are. */
    @PostMapping("/{accountId}/authenticator-removal")
    ResponseEntity<Void> removeAuthenticator(Principal principal, @PathVariable UUID accountId,
                                             @Valid @RequestBody CodeRequest request) {
        removeAuthenticator.remove(principal.getName(), accountId, request.code());
        return ResponseEntity.noContent().build();
    }

    private static Instant endOf(LocalDate lastDay) {
        return lastDay == null ? null : lastDay.plusDays(1).atStartOfDay(CHURCH_ZONE).toInstant();
    }

    private static LocalDate lastDayOf(Instant end) {
        return end == null ? null : end.atZone(CHURCH_ZONE).toLocalDate().minusDays(1);
    }

    /** @param lastDay last day of the suspension, included; {@code null} until someone ends it */
    record SuspensionRequest(
            @NotBlank(message = "Escribe el motivo de la suspensión.")
            @Size(max = StatusChange.REASON_MAX, message = "Usa máximo {max} caracteres.")
            String reason, LocalDate lastDay) {
    }

    /** @param code of the person, to be sure of who it is */
    record ClosureRequest(
            @NotBlank(message = "Escribe el motivo.")
            @Size(max = StatusChange.REASON_MAX, message = "Usa máximo {max} caracteres.")
            String reason,
            @NotBlank(message = "Escribe el código de la persona.")
            @Size(max = 20, message = "Usa máximo {max} caracteres.")
            String code) {
    }

    /** @param code of the person, to be sure of who it is */
    record CodeRequest(
            @NotBlank(message = "Escribe el código de la persona.")
            @Size(max = 20, message = "Usa máximo {max} caracteres.")
            String code) {
    }

    record VerificationRequest(@NotNull(message = "Indica si la persona queda verificada.") Boolean verified) {
    }

    /**
     * @param scopeId group, ministry or sector, only for the roles that lead one
     * @param lastDay last day the role works, included; {@code null} when it has no end date
     */
    record GrantRequest(@NotNull(message = "Elige un rol.") Role role, UUID scopeId, LocalDate lastDay) {
        Instant expiresAt() {
            return endOf(lastDay);
        }
    }

    /**
     * @param suspension reason and day, only for those who may suspend
     * @param closure    the same, with the last day to undo it
     * @param relation   with the church, only for those who verify people; {@code null} while nobody confirmed it
     */
    record AccountResponse(UUID id, String displayName, String code, String verification, boolean self,
                           boolean superAdmin, boolean suspended, SuspensionResponse suspension,
                           boolean closed, SuspensionResponse closure, List<RoleResponse> roles,
                           String relation) {
        static AccountResponse of(AccountRoles found, Account caller, StatusChange stop,
                                  Map<UUID, Scope> scopes, String relation) {
            final Account account = found.account();
            final boolean closed = account.status() == AccountStatus.CLOSED;
            return new AccountResponse(account.id(), account.displayName(), account.code(),
                    account.verification().name(), account.id().equals(caller.id()), found.superAdmin(),
                    account.status() == AccountStatus.SUSPENDED, SuspensionResponse.of(closed ? null : stop),
                    closed, SuspensionResponse.of(closed ? stop : null),
                    found.assignments().stream().map(role -> RoleResponse.of(role, scopes)).toList(), relation);
        }
    }

    /** @param lastDay {@code null} until someone ends it */
    record SuspensionResponse(String reason, Instant since, LocalDate lastDay) {
        static SuspensionResponse of(StatusChange change) {
            return change == null ? null : new SuspensionResponse(change.reason(), change.changedAt(),
                    lastDayOf(change.until()));
        }
    }

    record RoleResponse(UUID id, Role role, UUID scopeId, String scopeName, LocalDate lastDay) {
        static RoleResponse of(RoleAssignment assignment, Map<UUID, Scope> scopes) {
            final Scope scope = assignment.scopeId() == null ? null : scopes.get(assignment.scopeId());
            return new RoleResponse(assignment.id(), assignment.role(), assignment.scopeId(),
                    scope == null ? null : scope.name(), lastDayOf(assignment.expiresAt()));
        }
    }
}
