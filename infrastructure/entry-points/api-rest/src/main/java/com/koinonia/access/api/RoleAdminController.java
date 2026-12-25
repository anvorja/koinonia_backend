package com.koinonia.access.api;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.usecase.ChangeRolesUseCase;
import com.koinonia.access.usecase.ChangeVerificationUseCase;
import com.koinonia.access.usecase.FindAccountsUseCase;
import com.koinonia.access.usecase.ResolveAccountUseCase;
import com.koinonia.access.usecase.ResolveRolesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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

    RoleAdminController(ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                        FindAccountsUseCase findAccounts, ChangeRolesUseCase changeRoles,
                        ChangeVerificationUseCase changeVerification) {
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.findAccounts = findAccounts;
        this.changeRoles = changeRoles;
        this.changeVerification = changeVerification;
    }

    @GetMapping
    List<AccountResponse> find(Principal principal, @RequestParam(defaultValue = "") String query) {
        final AccountRoles caller = resolveRoles.of(resolveAccount.resolve(principal.getName()));
        return findAccounts.find(caller, query).stream()
                .map(found -> AccountResponse.of(found, caller.account())).toList();
    }

    @PostMapping("/{accountId}/roles")
    ResponseEntity<RoleResponse> grant(Principal principal, @PathVariable UUID accountId,
                                       @Valid @RequestBody GrantRequest request) {
        final RoleAssignment granted =
                changeRoles.grant(principal.getName(), accountId, request.role(), request.expiresAt());
        return ResponseEntity
                .created(URI.create("/api/v1/admin/accounts/" + accountId + "/roles/" + granted.id()))
                .body(RoleResponse.of(granted));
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

    record VerificationRequest(@NotNull(message = "Indica si la persona queda verificada.") Boolean verified) {
    }

    /** @param lastDay last day the role works, included; {@code null} when it has no end date */
    record GrantRequest(@NotNull(message = "Elige un rol.") Role role, LocalDate lastDay) {
        Instant expiresAt() {
            return lastDay == null ? null : lastDay.plusDays(1).atStartOfDay(CHURCH_ZONE).toInstant();
        }
    }

    record AccountResponse(UUID id, String displayName, String code, String verification, boolean self,
                           boolean superAdmin, List<RoleResponse> roles) {
        static AccountResponse of(AccountRoles found, Account caller) {
            final Account account = found.account();
            return new AccountResponse(account.id(), account.displayName(), account.code(),
                    account.verification().name(), account.id().equals(caller.id()), found.superAdmin(),
                    found.assignments().stream().map(RoleResponse::of).toList());
        }
    }

    record RoleResponse(UUID id, Role role, LocalDate lastDay) {
        static RoleResponse of(RoleAssignment assignment) {
            return new RoleResponse(assignment.id(), assignment.role(), assignment.expiresAt() == null ? null
                    : assignment.expiresAt().atZone(CHURCH_ZONE).toLocalDate().minusDays(1));
        }
    }
}
