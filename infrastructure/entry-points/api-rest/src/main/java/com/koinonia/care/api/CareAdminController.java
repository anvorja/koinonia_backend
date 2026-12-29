package com.koinonia.care.api;

import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareStatus;
import com.koinonia.care.model.Help;
import com.koinonia.care.model.Incident;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.usecase.AttendIncidentsUseCase;
import com.koinonia.care.usecase.CoordinateCareUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The pastors and the care team. The office may only write a case down. */
@RestController
@RequestMapping("/api/v1/admin")
class CareAdminController {
    private final CoordinateCareUseCase care;
    private final AttendIncidentsUseCase incidents;

    CareAdminController(CoordinateCareUseCase care, AttendIncidentsUseCase incidents) {
        this.care = care;
        this.incidents = incidents;
    }

    @GetMapping("/care")
    ResponseEntity<DeskResponse> desk(Principal principal) {
        final CoordinateCareUseCase.Desk desk = care.desk(principal.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new DeskResponse(desk.cases().stream().map(CaseResponse::of).toList(),
                        desk.team().stream().map(each -> new PersonResponse(each.id(), each.displayName())).toList(),
                        desk.companions().stream().map(each -> new PersonResponse(each.id(), each.name())).toList()));
    }

    @PostMapping("/care")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(Principal principal, @RequestBody RegisterBody body) {
        care.register(principal.getName(), body.recordId(), body.help(), body.allowed());
    }

    @PutMapping("/care/{id}/responsible")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void give(Principal principal, @PathVariable UUID id, @RequestBody ResponsibleBody body) {
        care.give(principal.getName(), id, body.accountId(), body.version());
    }

    @GetMapping("/care/{id}/phone")
    ResponseEntity<PhoneResponse> phone(Principal principal, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new PhoneResponse(care.phone(principal.getName(), id)));
    }

    @PostMapping("/care/{id}/visits")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void propose(Principal principal, @PathVariable UUID id, @RequestBody ProposalBody body) {
        care.propose(principal.getName(), id, body.day(), body.at(), body.companions(), body.version());
    }

    @PostMapping("/care/{id}/visits/{visitId}/acceptance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(Principal principal, @PathVariable UUID id, @PathVariable UUID visitId) {
        care.acceptFor(principal.getName(), id, visitId);
    }

    @PostMapping("/care/{id}/visits/{visitId}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal, @PathVariable UUID id, @PathVariable UUID visitId) {
        care.cancelVisit(principal.getName(), id, visitId);
    }

    @PostMapping("/care/{id}/talk")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void talked(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        care.talked(principal.getName(), id, body.version());
    }

    @PostMapping("/care/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        care.close(principal.getName(), id, body.version());
    }

    @GetMapping("/care-incidents")
    ResponseEntity<List<IncidentResponse>> incidents(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(incidents.list(principal.getName()).stream().map(IncidentResponse::of).toList());
    }

    @PostMapping("/care-incidents/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(Principal principal, @PathVariable UUID id, @RequestBody ReviewBody body) {
        incidents.review(principal.getName(), id, body.outcome());
    }

    /** @param allowed the person lets the church write this down */
    record RegisterBody(UUID recordId, Set<Help> help, boolean allowed) {
    }

    /** @param accountId {@code null} for the caller */
    record ResponsibleBody(UUID accountId, int version) {
    }

    record ProposalBody(LocalDate day, LocalTime at, List<UUID> companions, int version) {
    }

    record VersionBody(int version) {
    }

    record ReviewBody(String outcome) {
        @Override
        public String toString() {
            return "ReviewBody[hidden]";
        }
    }

    /**
     * @param team       who may be responsible
     * @param companions who may go
     */
    record DeskResponse(List<CaseResponse> cases, List<PersonResponse> team, List<PersonResponse> companions) {
    }

    record PersonResponse(UUID id, String name) {
    }

    record PhoneResponse(String phone) {
        @Override
        public String toString() {
            return "PhoneResponse[hidden]";
        }
    }

    /**
     * @param usesApp     the person accepts the visits in the application
     * @param talkPending a visit ended and nobody asked the person how it went
     * @param visitsDone  the first one needs two people
     * @param visit       the newest one; {@code null} without any
     */
    record CaseResponse(UUID id, String name, List<Help> help, CareStatus status, String responsible, boolean mine,
                        boolean usesApp, boolean talkPending, int visitsDone, VisitResponse visit, Instant createdAt,
                        int version) {
        static CaseResponse of(CoordinateCareUseCase.Case given) {
            final CareCase care = given.care();
            return new CaseResponse(care.id(), given.name(), care.help().stream().sorted().toList(), care.status(),
                    given.responsible(), given.mine(), care.accountId() != null, care.talkPending(), given.visits(),
                    given.last() == null ? null : VisitResponse.of(given.last(), given.companions()),
                    care.createdAt(), care.version());
        }
    }

    record VisitResponse(UUID id, LocalDate day, LocalTime at, OutingStatus status, List<String> companions) {
        static VisitResponse of(Outing visit, List<String> companions) {
            return new VisitResponse(visit.id(), visit.day(), visit.at(), visit.status(), companions);
        }
    }

    record IncidentResponse(UUID id, String person, String reporter, String about, String text, Instant createdAt,
                            String reviewer, String outcome, Instant reviewedAt) {
        static IncidentResponse of(AttendIncidentsUseCase.Reported given) {
            final Incident incident = given.incident();
            return new IncidentResponse(incident.id(), given.person(), given.reporter(), given.about(),
                    incident.text(), incident.createdAt(), given.reviewer(), incident.outcome(),
                    incident.reviewedAt());
        }

        @Override
        public String toString() {
            return "IncidentResponse[hidden]";
        }
    }
}
