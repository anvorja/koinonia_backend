package com.koinonia.volunteers.api;

import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.usecase.ClearVolunteersUseCase;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Only for the pastors: who may care for children or vulnerable people, or handle money. */
@RestController
@RequestMapping("/api/v1/admin/clearances")
class ClearanceController {
    private final ClearVolunteersUseCase clearVolunteers;

    ClearanceController(ClearVolunteersUseCase clearVolunteers) {
        this.clearVolunteers = clearVolunteers;
    }

    @GetMapping
    DeskResponse desk(Principal principal) {
        final ClearVolunteersUseCase.Desk desk = clearVolunteers.desk(principal.getName());
        return new DeskResponse(desk.waiting().stream().map(WaitingResponse::of).toList(),
                desk.cleared().stream().map(ClearedResponse::of).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(Principal principal, @RequestBody ClearanceBody body) {
        clearVolunteers.clear(principal.getName(), body.code(), body.risk(), body.basis(), body.until());
    }

    @DeleteMapping("/{accountId}/{risk}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(Principal principal, @PathVariable UUID accountId, @PathVariable String risk) {
        clearVolunteers.revoke(principal.getName(), accountId, risk);
    }

    record ClearanceBody(String code, Risk risk, String basis, LocalDate until) {
    }

    record DeskResponse(List<WaitingResponse> waiting, List<ClearedResponse> cleared) {
    }

    record WaitingResponse(String name, String code, Risk risk, String service, String ministry, boolean own) {
        static WaitingResponse of(ClearVolunteersUseCase.Waiting waiting) {
            return new WaitingResponse(waiting.person().displayName(), waiting.person().code(), waiting.risk(),
                    waiting.service(), waiting.ministry(), waiting.own());
        }
    }

    record ClearedResponse(UUID accountId, String name, String code, Risk risk, String basis, LocalDate until,
                           String by, boolean current) {
        static ClearedResponse of(ClearVolunteersUseCase.Cleared cleared) {
            final Clearance clearance = cleared.clearance();
            return new ClearedResponse(clearance.accountId(), cleared.person().displayName(), cleared.person().code(),
                    clearance.risk(), clearance.basis(), clearance.until(),
                    cleared.by() == null ? null : cleared.by().displayName(), cleared.current());
        }
    }
}
