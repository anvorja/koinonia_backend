package com.koinonia.safety.api;

import com.koinonia.access.Identity;
import com.koinonia.safety.model.Avoid;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportCategory;
import com.koinonia.safety.model.ReportEvent;
import com.koinonia.safety.model.ReportOutcome;
import com.koinonia.safety.model.ReportStatus;
import com.koinonia.safety.usecase.AttendReportsUseCase;
import java.security.Principal;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reports, only for the team that attends them. */
@RestController
@RequestMapping("/api/v1/admin/reports")
class ReportAdminController {
    private final AttendReportsUseCase attendReports;

    ReportAdminController(AttendReportsUseCase attendReports) {
        this.attendReports = attendReports;
    }

    @GetMapping
    List<ListedResponse> list(Principal principal, @RequestParam(defaultValue = "false") boolean closed) {
        return attendReports.list(principal.getName(), closed).stream().map(ListedResponse::of).toList();
    }

    @GetMapping("/{id}")
    ReportResponse view(Principal principal, @PathVariable UUID id) {
        return ReportResponse.of(attendReports.view(principal.getName(), id));
    }

    @PostMapping("/{id}/assignment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void take(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        attendReports.take(principal.getName(), id, body.version());
    }

    @PutMapping("/{id}/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void link(Principal principal, @PathVariable UUID id, @RequestBody AccountBody body) {
        attendReports.link(principal.getName(), id, body.code(), body.version());
    }

    @PostMapping("/{id}/notes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void note(Principal principal, @PathVariable UUID id, @RequestBody TextBody body) {
        attendReports.note(principal.getName(), id, body.text());
    }

    @PutMapping("/{id}/hidden-profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hideProfile(Principal principal, @PathVariable UUID id, @RequestBody TextBody body) {
        attendReports.hideProfile(principal.getName(), id, body.text());
    }

    @DeleteMapping("/{id}/hidden-profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void showProfile(Principal principal, @PathVariable UUID id) {
        attendReports.showProfile(principal.getName(), id);
    }

    @PostMapping("/{id}/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody ClosureBody body) {
        attendReports.close(principal.getName(), id, body.outcome(), body.answer(), body.version());
    }

    @PostMapping("/{id}/reopening")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reopen(Principal principal, @PathVariable UUID id, @RequestBody ReopeningBody body) {
        attendReports.reopen(principal.getName(), id, body.reason(), body.version());
    }

    record VersionBody(int version) {
    }

    record AccountBody(String code, int version) {
    }

    record TextBody(String text) {
        @Override
        public String toString() {
            return "TextBody[hidden]";
        }
    }

    record ClosureBody(ReportOutcome outcome, String answer, int version) {
    }

    record ReopeningBody(String reason, int version) {
    }

    record PersonResponse(UUID id, String displayName, String code) {
        static PersonResponse of(Identity person) {
            return person == null ? null : new PersonResponse(person.id(), person.displayName(), person.code());
        }
    }

    /** Without the text: reading it leaves a trace. */
    record ListedResponse(UUID id, ReportCategory category, boolean urgent, ReportStatus status,
                          PersonResponse account, String responsible, ReportOutcome outcome, Instant createdAt) {
        static ListedResponse of(AttendReportsUseCase.Listed listed) {
            final Report report = listed.report();
            return new ListedResponse(report.id(), report.category(), report.category().isUrgent(), report.status(),
                    PersonResponse.of(listed.account()),
                    listed.responsible() == null ? null : listed.responsible().displayName(), report.outcome(),
                    report.createdAt());
        }
    }

    record ReportResponse(UUID id, ReportCategory category, boolean urgent, String description, String person,
                          String talent, Avoid avoid, ReportStatus status, ReportOutcome outcome, String answer,
                          Instant createdAt, int version, PersonResponse reporter, PersonResponse account,
                          String responsible,
                          boolean mine, boolean suspended, boolean profileHidden, List<StepResponse> steps) {
        static ReportResponse of(AttendReportsUseCase.ReportFile file) {
            final Report report = file.report();
            return new ReportResponse(report.id(), report.category(), report.category().isUrgent(),
                    report.description(), report.person(), report.talent(), report.avoid(), report.status(),
                    report.outcome(), report.answer(), report.createdAt(), report.version(),
                    PersonResponse.of(file.reporter()),
                    PersonResponse.of(file.account()),
                    file.responsible() == null ? null : file.responsible().displayName(), file.mine(),
                    file.suspended(), file.profileHidden(), file.steps().stream().map(StepResponse::of).toList());
        }
    }

    record StepResponse(ReportEvent.Kind kind, String note, String by, Instant at) {
        static StepResponse of(AttendReportsUseCase.Step step) {
            return new StepResponse(step.event().kind(), step.event().note(),
                    step.actor() == null ? null : step.actor().displayName(), step.event().at());
        }
    }
}
