package com.koinonia.overview.api;

import com.koinonia.overview.usecase.SummarizeServiceUseCase;
import com.koinonia.shared.SmallCells;
import java.security.Principal;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** How the community serves, in figures and without names. */
@RestController
@RequestMapping("/api/v1/admin/service-summary")
class OverviewController {
    private final SummarizeServiceUseCase summarizeService;

    OverviewController(SummarizeServiceUseCase summarizeService) {
        this.summarizeService = summarizeService;
    }

    @GetMapping
    SummaryResponse summary(Principal principal) {
        final SummarizeServiceUseCase.Summary found = summarizeService.summary(principal.getName());
        return new SummaryResponse(SmallCells.MINIMUM, found.at(), found.groups(), found.services(), found.trips(),
                found.newcomers());
    }

    /** @param minimum a null figure is hidden: it is about fewer people than this */
    record SummaryResponse(int minimum, Instant at, SummarizeServiceUseCase.Groups groups,
                           SummarizeServiceUseCase.Services services, SummarizeServiceUseCase.Trips trips,
                           SummarizeServiceUseCase.Newcomers newcomers) {
    }
}
