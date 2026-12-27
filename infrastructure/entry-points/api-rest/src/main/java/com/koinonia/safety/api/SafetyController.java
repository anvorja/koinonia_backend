package com.koinonia.safety.api;

import com.koinonia.access.Identity;
import com.koinonia.safety.model.Avoid;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportCategory;
import com.koinonia.safety.model.ReportStatus;
import com.koinonia.safety.usecase.BlockPeopleUseCase;
import com.koinonia.safety.usecase.ReportPeopleUseCase;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What each person does to protect themselves and others. */
@RestController
@RequestMapping("/api/v1/safety")
class SafetyController {
    private final ReportPeopleUseCase reportPeople;
    private final BlockPeopleUseCase blockPeople;

    SafetyController(ReportPeopleUseCase reportPeople, BlockPeopleUseCase blockPeople) {
        this.reportPeople = reportPeople;
        this.blockPeople = blockPeople;
    }

    @GetMapping("/reports")
    List<OwnReportResponse> reports(Principal principal) {
        return reportPeople.list(principal.getName()).stream().map(OwnReportResponse::of).toList();
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    OwnReportResponse report(Principal principal, @RequestBody ReportBody body) {
        return OwnReportResponse.of(reportPeople.send(principal.getName(), new ReportPeopleUseCase.NewReport(
                body.category(), body.description(), body.person(), body.accountId(), body.talentId(), body.avoid())));
    }

    @GetMapping("/blocks")
    List<BlockedResponse> blocks(Principal principal) {
        return blockPeople.list(principal.getName()).stream().map(BlockedResponse::of).toList();
    }

    @PutMapping("/blocks/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(Principal principal, @PathVariable UUID accountId) {
        blockPeople.block(principal.getName(), accountId);
    }

    @DeleteMapping("/blocks/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(Principal principal, @PathVariable UUID accountId) {
        blockPeople.unblock(principal.getName(), accountId);
    }

    /** Its text never reaches a log. */
    record ReportBody(ReportCategory category, String description, String person, UUID accountId, UUID talentId,
                      Avoid avoid) {
        @Override
        public String toString() {
            return "ReportBody[hidden]";
        }
    }

    /** Neither the measures nor who attended it: only that it was, and the answer. */
    record OwnReportResponse(UUID id, ReportCategory category, String description, String person,
                             ReportStatus status, String answer, Instant createdAt) {
        static OwnReportResponse of(Report report) {
            return new OwnReportResponse(report.id(), report.category(), report.description(), report.person(),
                    report.status(), report.answer(), report.createdAt());
        }
    }

    record BlockedResponse(UUID accountId, String displayName) {
        static BlockedResponse of(Identity person) {
            return new BlockedResponse(person.id(), person.displayName());
        }
    }
}
