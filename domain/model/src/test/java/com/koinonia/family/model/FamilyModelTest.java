package com.koinonia.family.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.DomainException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class FamilyModelTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-26");
    private static final UUID ANA = UUID.randomUUID();
    private static final UUID LUIS = UUID.randomUUID();

    @Test
    void everyTieReadsTheSameFromBothSides() {
        for (final TieKind kind : TieKind.values()) {
            assertThat(kind.inverse().inverse()).isEqualTo(kind);
        }
        final Tie tie = Tie.propose(ANA, LUIS, TieKind.STEP_PARENT, List.of(), NOW);
        assertThat(tie.kindFor(ANA)).isEqualTo(TieKind.STEP_PARENT);
        assertThat(tie.kindFor(LUIS)).isEqualTo(TieKind.STEP_CHILD);
        assertThat(tie.other(ANA)).isEqualTo(LUIS);
        assertThat(tie.other(LUIS)).isEqualTo(ANA);
    }

    @Test
    void onlyTheOtherPersonConfirms() {
        final Tie tie = propose(List.of());
        rejected("NOT_FOUND", () -> tie.answer(ANA, true, NOW));
        final Tie confirmed = tie.answer(LUIS, true, NOW);
        assertThat(confirmed.status()).isEqualTo(TieStatus.CONFIRMED);
        rejected("FAMILY_CHANGED", () -> confirmed.answer(LUIS, false, NOW));
        assertThat(confirmed.end(ANA, NOW).status()).isEqualTo(TieStatus.ENDED);
        assertThat(confirmed.end(LUIS, NOW).isOpen()).isFalse();
        assertThat(tie.end(ANA, NOW).status()).isEqualTo(TieStatus.WITHDRAWN);
        rejected("FAMILY_CHANGED", () -> tie.end(LUIS, NOW));
        rejected("INVALID_FAMILY", () -> Tie.propose(ANA, LUIS, null, List.of(), NOW));
    }

    @Test
    void aCorrectionReadsTheSameFromBothSidesAndEndsWithTheTie() {
        final Tie tie = propose(List.of());
        rejected("FAMILY_CHANGED", () -> tie.correct(ANA, TieKind.SIBLING));
        final Tie confirmed = tie.answer(LUIS, true, NOW);
        assertThat(confirmed.confirmedAt()).isEqualTo(NOW);
        assertThat(confirmed.correctionFor(ANA)).isNull();
        rejected("INVALID_FAMILY", () -> confirmed.correct(ANA, null));
        rejected("INVALID_FAMILY", () -> confirmed.correct(ANA, TieKind.SPOUSE));
        rejected("FAMILY_CHANGED", () -> confirmed.answerCorrection(ANA, false));
        final Tie asked = confirmed.correct(LUIS, TieKind.PARENT);
        assertThat(asked.correctionFor(LUIS)).isEqualTo(TieKind.PARENT);
        assertThat(asked.correctionFor(ANA)).isEqualTo(TieKind.CHILD);
        rejected("ALREADY_THERE", () -> asked.correct(ANA, TieKind.SIBLING));
        assertThat(asked.answerCorrection(ANA, true).kindFor(LUIS)).isEqualTo(TieKind.PARENT);
        assertThat(asked.answerCorrection(ANA, false)).isEqualTo(confirmed);
        final Tie ended = asked.end(ANA, NOW.plusSeconds(60));
        assertThat(ended.correction()).isNull();
        assertThat(ended.confirmedAt()).isEqualTo(NOW);
    }

    @Test
    void nobodyInsistsAfterANo() {
        final Tie tie = propose(List.of());
        rejected("ALREADY_THERE", () -> propose(List.of(tie)));
        rejected("ALREADY_THERE", () -> Tie.propose(LUIS, ANA, TieKind.SPOUSE, List.of(tie), NOW));
        rejected("ALREADY_THERE", () -> propose(List.of(tie.answer(LUIS, true, NOW))));
        final Tie no = tie.answer(LUIS, false, NOW);
        rejected("ALREADY_THERE", () -> propose(List.of(no)));
        assertThat(Tie.propose(LUIS, ANA, TieKind.SPOUSE, List.of(no), NOW).isOpen()).isTrue();
        assertThat(Tie.propose(ANA, LUIS, TieKind.SPOUSE, List.of(no), NOW.plus(Tie.REST)).isOpen()).isTrue();
        assertThat(propose(List.of(tie.end(ANA, NOW))).isOpen()).isTrue();
    }

    @Test
    void onlySomeoneUnderEighteenIsRepresented() {
        assertThat(declare(TieKind.PARENT, "2008-12-27").status()).isEqualTo(MinorStatus.OPEN);
        rejected("INVALID_FAMILY", () -> declare(TieKind.PARENT, "2008-12-26"));
        rejected("INVALID_FAMILY", () -> declare(TieKind.PARENT, "2026-12-27"));
        rejected("INVALID_FAMILY", () -> declare(TieKind.CHILD, "2015-01-01"));
        rejected("INVALID_FAMILY", () -> declare(null, "2015-01-01"));
        rejected("INVALID_FAMILY", () ->
                Minor.declare(ANA, TieKind.PARENT, "Sofía", null, 1, TODAY, NOW));
        rejected("INVALID_FAMILY", () ->
                Minor.declare(ANA, TieKind.PARENT, " a ", TODAY, 1, TODAY, NOW));
    }

    @Test
    void onceConfirmedOnlyTheRecordSaysWhoTheMinorIs() {
        final Minor minor = declare(TieKind.GUARDIAN, "2015-01-01");
        final UUID record = UUID.randomUUID();
        rejected("FAMILY_CHANGED", () -> minor.confirm(record, 2));
        final Minor confirmed = minor.confirm(record, 1);
        assertThat(confirmed.legalName()).isNull();
        assertThat(confirmed.birthDate()).isNull();
        assertThat(confirmed.recordId()).isEqualTo(record);
        rejected("FAMILY_CHANGED", () -> confirmed.reject("No es", 2));
        assertThat(minor.reject("Falta el registro", 1).answer()).isEqualTo("Falta el registro");
        assertThat(Minor.note(" Registro   civil ")).isEqualTo("Registro civil");
        rejected("INVALID_FAMILY", () -> Minor.note("x"));
        rejected("INVALID_FAMILY", () -> Minor.note("x".repeat(Minor.NOTE_MAX + 1)));
    }

    @Test
    void theEvidenceDoesNotNameTheMinor() {
        final Minor minor = declare(TieKind.PARENT, "2015-01-01");
        final MinorEvent authorized = MinorEvent.of(minor, MinorEvent.Action.AUTHORIZED, null, ANA, NOW);
        assertThat(authorized.policy()).isEqualTo(3);
        assertThat(authorized.toString()).doesNotContain("Sofía", "2015-01");
        assertThat(MinorEvent.of(minor, MinorEvent.Action.WITHDRAWN, null, ANA, NOW).policy()).isNull();
    }

    @Test
    void aHomeHasANameAndNoAddress() {
        assertThat(Home.open("  Casa   de los Pérez ").name()).isEqualTo("Casa de los Pérez");
        rejected("INVALID_FAMILY", () -> Home.open(null));
        final Home old = Home.open("Casa vieja");
        assertThat(old.rename("Casa nueva")).isEqualTo(new Home(old.id(), "Casa nueva"));
        final HomeMember late = HomeMember.founder(old.id(), ANA, NOW);
        assertThat(HomeStay.of(late, old, NOW.minusSeconds(1)).until()).isEqualTo(NOW);
        final UUID home = UUID.randomUUID();
        assertThat(HomeMember.founder(home, ANA, NOW).active()).isTrue();
        assertThat(HomeMember.invited(home, LUIS, ANA, NOW).active()).isFalse();
        assertThat(HomeMember.minor(home, LUIS, ANA, NOW).accountId()).isNull();
    }

    private static Tie propose(List<Tie> before) {
        return Tie.propose(ANA, LUIS, TieKind.SPOUSE, before, NOW);
    }

    private static Minor declare(TieKind kind, String birthDate) {
        return Minor.declare(ANA, kind, "Sofía Prueba", LocalDate.parse(birthDate), 3, TODAY, NOW);
    }

    private static void rejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }
}
