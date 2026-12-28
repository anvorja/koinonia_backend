package com.koinonia.people.api;

import com.koinonia.access.RoleHolders;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordTotals.Missing;
import com.koinonia.people.model.SmallCells;
import com.koinonia.people.usecase.ViewIndicatorsUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Figures of the community, without names. */
@RestController
@RequestMapping("/api/v1/admin/indicators")
class IndicatorController {
    private final ViewIndicatorsUseCase viewIndicators;

    IndicatorController(ViewIndicatorsUseCase viewIndicators) {
        this.viewIndicators = viewIndicators;
    }

    @GetMapping
    IndicatorsResponse view(Principal principal) {
        return IndicatorsResponse.of(viewIndicators.view(principal.getName()));
    }

    /** @param minimum a null figure is hidden: it is about fewer people than this, or would give another one away */
    record IndicatorsResponse(int minimum, Integer people, Map<Membership, Integer> membership,
                              Map<Baptism, Integer> baptism, Map<Missing, Integer> missing,
                              RoleHolders.Count roles, LastImport lastImport, Instant at) {
        static IndicatorsResponse of(ViewIndicatorsUseCase.Indicators found) {
            return new IndicatorsResponse(SmallCells.MINIMUM, found.people(), found.membership(), found.baptism(),
                    found.missing(), found.roles(), found.lastImport().map(LastImport::of).orElse(null), found.at());
        }
    }

    record LastImport(Instant finishedAt, ImportJob.Totals totals) {
        static LastImport of(ImportJob job) {
            return new LastImport(job.finishedAt(), job.totals());
        }
    }
}
