package com.koinonia.safety.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.DomainException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReportTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private final UUID reporter = UUID.randomUUID();
    private final UUID reported = UUID.randomUUID();
    private final UUID carer = UUID.randomUUID();

    @Test
    void itNeedsToSayWhatHappened() {
        final Report report = send(Avoid.NOBODY, "  Me escribe todos los días.\nNo quiero.  ", " Juan ");
        assertThat(report.description()).isEqualTo("Me escribe todos los días.\nNo quiero.");
        assertThat(report.person()).isEqualTo("Juan");
        assertThat(send(null, "Algo que pasó", " ")).satisfies(each -> {
            assertThat(each.person()).isNull();
            assertThat(each.avoid()).isEqualTo(Avoid.NOBODY);
        });
        invalid(() -> send(Avoid.NOBODY, "corto", null));
        invalid(() -> send(Avoid.NOBODY, null, null));
        invalid(() -> send(Avoid.NOBODY, "x".repeat(Report.DESCRIPTION_MAX + 1), null));
        invalid(() -> send(Avoid.NOBODY, "Algo que pasó", "x".repeat(Report.PERSON_MAX + 1)));
        invalid(() -> Report.send(reporter, null, "Algo que pasó", null, null, null, null, NOW));
        invalid(() -> Report.send(reporter, ReportCategory.FRAUD, "Algo que pasó", null, reporter, null, null, NOW));
    }

    @Test
    void nobodyReadsWhatIsAboutThemNorWhatWasKeptFromThem() {
        final Report open = send(Avoid.NOBODY, "Algo que pasó", null);
        assertThat(open.isVisibleTo(new Reviewer(carer, true, true))).isTrue();
        assertThat(open.isVisibleTo(new Reviewer(reporter, false, true))).isFalse();
        assertThat(open.isVisibleTo(new Reviewer(reported, true, false))).isFalse();
        final Report noPastors = send(Avoid.PASTORS, "Algo que pasó", null);
        assertThat(noPastors.isVisibleTo(new Reviewer(carer, true, true))).isFalse();
        assertThat(noPastors.isVisibleTo(new Reviewer(carer, false, true))).isTrue();
        final Report noTeam = send(Avoid.CARE_TEAM, "Algo que pasó", null);
        assertThat(noTeam.isVisibleTo(new Reviewer(carer, false, true))).isFalse();
        assertThat(noTeam.isVisibleTo(new Reviewer(carer, false, false))).isTrue();
    }

    @Test
    void onlyWhoAttendsItDecides() {
        final Report received = send(Avoid.NOBODY, "Algo que pasó", null);
        rejected("REPORT_STATUS", () -> received.close(carer, ReportOutcome.MEASURES, "Lo atendimos"));
        final Report taken = received.take(carer);
        assertThat(taken.version()).isEqualTo(2);
        rejected("REPORT_STATUS", () -> taken.take(carer));
        rejected("REPORT_STATUS", () -> taken.close(reported, ReportOutcome.MEASURES, "Lo atendimos"));
        assertThat(taken.take(reported).responsible()).isEqualTo(reported);
        assertThat(taken.about(null, carer).accountId()).isNull();
        invalid(() -> taken.about(reporter, carer));
        invalid(() -> taken.about(carer, carer));
        invalid(() -> taken.close(carer, null, "Lo atendimos"));
        invalid(() -> taken.close(carer, ReportOutcome.MEASURES, " "));

        final Report closed = taken.close(carer, ReportOutcome.REFERRED, " Lo atendimos ");
        assertThat(closed.answer()).isEqualTo("Lo atendimos");
        rejected("REPORT_STATUS", () -> closed.take(reported));
        rejected("REPORT_STATUS", () -> taken.reopen(carer));
        final Report again = closed.reopen(reported);
        assertThat(again.status()).isEqualTo(ReportStatus.IN_REVIEW);
        assertThat(again.answer()).isNull();
        assertThat(again.responsible()).isEqualTo(reported);
    }

    @Test
    void someCategoriesCannotWait() {
        assertThat(ReportCategory.VIOLENCE.isUrgent()).isTrue();
        assertThat(ReportCategory.MINOR_AT_RISK.isUrgent()).isTrue();
        assertThat(ReportCategory.FRAUD.isUrgent()).isFalse();
    }

    private Report send(Avoid avoid, String description, String person) {
        return Report.send(reporter, ReportCategory.HARASSMENT, description, person, reported, null, avoid, NOW);
    }

    private static void invalid(Runnable action) {
        rejected("INVALID_REPORT", action);
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }
}
