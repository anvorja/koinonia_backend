package com.koinonia.volunteers.api;

import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.usecase.OrganizeServiceUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For who leads a ministry, only about that one, and for the pastors. */
@RestController
@RequestMapping("/api/v1/admin/services")
class ServiceAdminController {
    private final OrganizeServiceUseCase organizeService;

    ServiceAdminController(OrganizeServiceUseCase organizeService) {
        this.organizeService = organizeService;
    }

    @GetMapping
    DeskResponse desk(Principal principal) {
        final OrganizeServiceUseCase.Desk desk = organizeService.desk(principal.getName());
        return new DeskResponse(desk.ministries(), desk.services().stream().map(OrganizedResponse::of).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedResponse publish(Principal principal, @RequestBody ServiceBody body) {
        return new CreatedResponse(organizeService.publish(principal.getName(), body.ministryId(), body.risk(),
                body.details()));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody ServiceBody body) {
        organizeService.edit(principal.getName(), id, body.details(),
                body.version() == null ? 0 : body.version());
    }

    @PostMapping("/{id}/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody EndBody body) {
        organizeService.close(principal.getName(), id, body.version());
    }

    @PostMapping("/{id}/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal, @PathVariable UUID id, @RequestBody EndBody body) {
        organizeService.cancel(principal.getName(), id, body.reason(), body.version());
    }

    @GetMapping("/{id}/people")
    List<PersonResponse> people(Principal principal, @PathVariable UUID id) {
        return organizeService.people(principal.getName(), id).stream().map(PersonResponse::of).toList();
    }

    @PostMapping("/{id}/people/{accountId}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId,
                @RequestBody AnswerBody body) {
        organizeService.answer(principal.getName(), id, accountId, body.accepted());
    }

    @DeleteMapping("/{id}/people/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId) {
        organizeService.dismiss(principal.getName(), id, accountId);
    }

    /** The ministry and the risk are only read when it is published. */
    record ServiceBody(UUID ministryId, Risk risk, String title, String tasks, String needs, String schedule,
                       String place, Integer capacity, LocalDate until, String chat, Integer version) {
        Opportunity.Details details() {
            return new Opportunity.Details(title, tasks, needs, schedule, place,
                    capacity == null ? 0 : capacity, until, chat);
        }
    }

    record EndBody(String reason, int version) {
    }

    record AnswerBody(boolean accepted) {
    }

    record CreatedResponse(UUID id) {
    }

    record DeskResponse(List<OrganizeServiceUseCase.Ministry> ministries, List<OrganizedResponse> services) {
    }

    record OrganizedResponse(UUID id, UUID ministryId, String ministry, Risk risk, String title, String tasks,
                             String needs, String schedule, String place, int capacity, LocalDate until, String chat,
                             Opportunity.Status status, String endedWhy, int assigned, int waiting, int version) {
        static OrganizedResponse of(OrganizeServiceUseCase.Organized organized) {
            final Opportunity opportunity = organized.opportunity();
            final Opportunity.Details details = opportunity.details();
            return new OrganizedResponse(opportunity.id(), opportunity.ministryId(), organized.ministry(),
                    opportunity.risk(), details.title(), details.tasks(), details.needs(), details.schedule(),
                    details.place(), details.capacity(), details.until(), details.chat(), opportunity.status(),
                    opportunity.endedWhy(), organized.assigned(), organized.waiting(), opportunity.version());
        }
    }

    record PersonResponse(UUID accountId, String name, String code, Candidacy.Status status, String message,
                          boolean cleared, Instant since) {
        static PersonResponse of(OrganizeServiceUseCase.Person person) {
            final Candidacy candidacy = person.candidacy();
            return new PersonResponse(candidacy.accountId(), person.identity().displayName(), person.identity().code(),
                    candidacy.status(), candidacy.message(), person.cleared(), candidacy.changedAt());
        }
    }
}
