package com.koinonia.people.usecase;

import com.koinonia.access.People;
import com.koinonia.access.RoleHolders;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordTotals;
import com.koinonia.people.model.RecordTotals.Missing;
import com.koinonia.people.model.SmallCells;
import com.koinonia.people.model.gateways.ImportRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/** The community in figures, without names, for those who keep the records. */
public class ViewIndicatorsUseCase {
    static final int LATEST = 50;

    private final People people;
    private final RoleHolders roles;
    private final OfficialRecordRepository records;
    private final ImportRepository imports;
    private final Clock clock;

    public ViewIndicatorsUseCase(People people, RoleHolders roles, OfficialRecordRepository records,
                                 ImportRepository imports, Clock clock) {
        this.people = people;
        this.roles = roles;
        this.records = records;
        this.imports = imports;
        this.clock = clock;
    }

    public Indicators view(String subject) {
        people.recordKeeper(subject);
        final RecordTotals totals = records.totals();
        return new Indicators(SmallCells.hide(totals.people()), SmallCells.hide(totals.membership()),
                SmallCells.hide(totals.baptism()), SmallCells.hideEach(totals.missing()), roles.count(),
                imports.findLatest(LATEST).stream()
                        .filter(job -> job.status() == ImportJob.Status.CONFIRMED).findFirst(),
                clock.instant());
    }

    /**
     * A null figure is about fewer people than can be told.
     *
     * @param roles exact: whoever keeps the records already sees who has each role
     */
    public record Indicators(Integer people, Map<Membership, Integer> membership, Map<Baptism, Integer> baptism,
                             Map<Missing, Integer> missing, RoleHolders.Count roles,
                             Optional<ImportJob> lastImport, Instant at) {
    }
}
