package com.koinonia.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordTotals;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class SmallCellsTest {
    @Test
    void aFigureAboutAFewPeopleIsNotTold() {
        assertThat(SmallCells.hide(0)).isZero();
        assertThat(SmallCells.hide(1)).isNull();
        assertThat(SmallCells.hide(4)).isNull();
        assertThat(SmallCells.hide(5)).isEqualTo(5);
    }

    @Test
    void theOnlyHiddenPartTakesTheNextOneWithIt() {
        assertThat(SmallCells.hide(Map.of("a", 40, "b", 9, "c", 2, "d", 0)))
                .containsEntry("a", 40).containsEntry("b", null).containsEntry("c", null).containsEntry("d", 0);
        assertThat(SmallCells.hide(Map.of("a", 40, "b", 3, "c", 2)))
                .containsEntry("a", 40).containsEntry("b", null).containsEntry("c", null);
        assertThat(SmallCells.hide(Map.of("a", 40, "b", 9))).containsEntry("a", 40).containsEntry("b", 9);
        assertThat(SmallCells.hide(Map.of("a", 3, "b", 0))).containsEntry("a", null).containsEntry("b", 0);
    }

    @Test
    void figuresThatAreNotPartsOfATotalAreHiddenOneByOne() {
        final RecordTotals totals = new RecordTotals(30, Map.of(Membership.MEMBER, 30), Map.of(Baptism.CONFIRMED, 30),
                Map.of(RecordTotals.Missing.EMAIL, 3, RecordTotals.Missing.ACCOUNT, 20));
        assertThat(SmallCells.hideEach(totals.missing())).containsEntry(RecordTotals.Missing.EMAIL, null)
                .containsEntry(RecordTotals.Missing.ACCOUNT, 20);
    }

    @Test
    void anImportIsCountedByWhatHappenedWithEachRow() {
        final List<ImportJob.RowResult> rows = Stream.of(ImportJob.Outcome.CREATED, ImportJob.Outcome.CREATED,
                        ImportJob.Outcome.UPDATED, ImportJob.Outcome.REJECTED)
                .map(outcome -> new ImportJob.RowResult(1, "K", outcome, null, List.of())).toList();
        assertThat(ImportJob.Totals.of(rows)).isEqualTo(new ImportJob.Totals(2, 1, 0, 1));
    }
}
