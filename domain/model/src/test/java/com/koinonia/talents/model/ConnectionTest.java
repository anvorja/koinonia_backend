package com.koinonia.talents.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.DomainException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConnectionTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final UUID ANA = UUID.randomUUID();
    private static final UUID LUIS = UUID.randomUUID();

    @Test
    void eachPhoneIsShownOnlyByItsOwnerAndOnlyAfterAYes() {
        final Connection asked = ask(ANA, LUIS);
        assertThat(asked.showsPhoneTo(LUIS)).isFalse();
        assertThat(asked.other(ANA)).isEqualTo(LUIS);
        assertThat(asked.other(LUIS)).isEqualTo(ANA);
        final Connection quiet = asked.answer(LUIS, true, " ", false, NOW);
        assertThat(quiet.answer()).isNull();
        assertThat(quiet.showsPhoneTo(LUIS)).isTrue();
        assertThat(quiet.showsPhoneTo(ANA)).isFalse();
        assertThat(asked.answer(LUIS, true, "Claro", true, NOW).showsPhoneTo(ANA)).isTrue();
        final Connection no = asked.answer(LUIS, false, null, true, NOW);
        assertThat(no.toPhone()).isFalse();
        assertThat(no.showsPhoneTo(LUIS)).isFalse();
        final Connection ended = quiet.end(LUIS, NOW);
        assertThat(ended.status()).isEqualTo(ConnectionStatus.ENDED);
        assertThat(ended.showsPhoneTo(LUIS)).isFalse();
    }

    @Test
    void onlyTheOneWhoWasAskedDecidesAndOnlyOnce() {
        final Connection asked = ask(ANA, LUIS);
        rejected("NOT_FOUND", () -> asked.answer(ANA, true, null, false, NOW));
        rejected("NOT_FOUND", () -> asked.end(UUID.randomUUID(), NOW));
        rejected("TALENT_CHANGED", () -> asked.end(LUIS, NOW));
        final Connection back = asked.end(ANA, NOW);
        assertThat(back.status()).isEqualTo(ConnectionStatus.WITHDRAWN);
        rejected("TALENT_CHANGED", () -> back.answer(LUIS, true, null, false, NOW));
        rejected("TALENT_CHANGED", () -> back.end(ANA, NOW));
    }

    @Test
    void eachOneSaysOnlyTheirPartOfTheResult() {
        final Connection asked = ask(ANA, LUIS);
        rejected("TALENT_CHANGED", () -> asked.result(ANA, true));
        rejected("NOT_FOUND", () -> asked.result(UUID.randomUUID(), true));
        final Connection said = asked.answer(LUIS, true, null, true, NOW).result(ANA, true);
        assertThat(said.fromDone()).isTrue();
        assertThat(said.toDone()).isNull();
        assertThat(said.showsPhoneTo(ANA)).isTrue();
        final Connection both = said.end(ANA, NOW).result(LUIS, false);
        assertThat(both.fromDone()).isTrue();
        assertThat(both.toDone()).isFalse();
        assertThat(both.result(ANA, null).fromDone()).isNull();
    }

    @Test
    void nobodyInsists() {
        final Connection asked = ask(ANA, LUIS);
        rejected("ALREADY_ASKED", () -> ask(ANA, LUIS, asked));
        rejected("ALREADY_ASKED", () -> ask(LUIS, ANA, asked));
        rejected("ALREADY_ASKED", () -> ask(ANA, LUIS, asked.answer(LUIS, true, null, false, NOW)));
        final Instant longAgo = NOW.minus(Connection.REST).minusSeconds(1);
        final Connection no = asked.answer(LUIS, false, null, false, NOW);
        rejected("ALREADY_ASKED", () -> ask(ANA, LUIS, no));
        // The one who said no may change their mind.
        assertThatCode(() -> ask(LUIS, ANA, no)).doesNotThrowAnyException();
        assertThatCode(() -> ask(ANA, LUIS, asked.answer(LUIS, false, null, false, longAgo)))
                .doesNotThrowAnyException();
        rejected("ALREADY_ASKED",
                () -> ask(LUIS, ANA, asked.answer(LUIS, true, null, false, NOW).end(ANA, NOW)));
        assertThatCode(() -> ask(ANA, LUIS, asked.end(ANA, NOW))).doesNotThrowAnyException();
        rejected("INVALID_TALENT", () -> Connection.ask(ANA, talent(LUIS), "Hola", false, List.of(), NOW));
    }

    private static Connection ask(UUID from, UUID to, Connection... before) {
        return Connection.ask(from, talent(to), "¿Me ayudas con una gotera?", true, List.of(before), NOW);
    }

    private static Talent talent(UUID owner) {
        return Talent.write(owner, new Talent.Draft(TalentKind.TRADE, TalentCategory.HOME_REPAIR, "Plomero", null,
                Terms.PAID));
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }
}
