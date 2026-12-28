package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.People;
import com.koinonia.access.RoleHolders;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordTotals;
import com.koinonia.people.model.RecordTotals.Missing;
import com.koinonia.people.model.gateways.ImportRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ViewIndicatorsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    private final People people = mock(People.class);
    private final RoleHolders roles = mock(RoleHolders.class);
    private final OfficialRecordRepository records = mock(OfficialRecordRepository.class);
    private final ImportRepository imports = mock(ImportRepository.class);

    @Test
    void tellsTheFiguresThatNameNobodyAndTheLastImportThatWasConfirmed() {
        final ImportJob open = ImportJob.open("a.xlsx", "h", List.of(), UUID.randomUUID(), NOW);
        final ImportJob done = open.finish(ImportJob.Status.CONFIRMED, new ImportJob.Totals(10, 0, 0, 1), NOW);
        when(records.totals()).thenReturn(new RecordTotals(30, Map.of(Membership.MEMBER, 28, Membership.NEWCOMER, 2),
                Map.of(Baptism.CONFIRMED, 30), Map.of(Missing.EMAIL, 3, Missing.ACCOUNT, 20)));
        final RoleHolders.Count count = new RoleHolders.Count(2, 9, Map.of("PASTOR", 2));
        when(roles.count()).thenReturn(count);
        when(imports.findLatest(ViewIndicatorsUseCase.LATEST)).thenReturn(List.of(open, done));

        final ViewIndicatorsUseCase.Indicators found =
                new ViewIndicatorsUseCase(people, roles, records, imports, Clock.fixed(NOW, ZoneOffset.UTC))
                        .view("ana");

        verify(people).recordKeeper("ana");
        assertThat(found.people()).isEqualTo(30);
        assertThat(found.membership()).containsEntry(Membership.MEMBER, null).containsEntry(Membership.NEWCOMER, null);
        assertThat(found.baptism()).containsEntry(Baptism.CONFIRMED, 30);
        assertThat(found.missing()).containsEntry(Missing.EMAIL, null).containsEntry(Missing.ACCOUNT, 20);
        assertThat(found.roles()).isEqualTo(count);
        assertThat(found.lastImport()).contains(done);
        assertThat(found.at()).isEqualTo(NOW);
    }
}
