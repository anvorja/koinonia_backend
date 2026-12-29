package com.koinonia.assistant.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AssistantTest {
    private static final Instant TUESDAY_NOON = Instant.parse("2026-12-29T12:00:00Z");
    private static final Tokens MILLION_READ = new Tokens(1_000_000, 0, 0, 0);
    private static final AssistantSettings SETTINGS =
            new AssistantSettings(false, AssistantModel.CLAUDE_HAIKU, 10, 1);

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Mi correo es ana.luz+1@correo.com.co ¿sirve? | Mi correo es [dato quitado] ¿sirve?",
        "Llámame al 300 123 45 67 por favor | Llámame al [dato quitado] por favor",
        "Mi cédula es 1.144.000.111 ¿la piden? | Mi cédula es [dato quitado] ¿la piden?",
        "Vivo en la Calle 5 # 38-25 apto 201, ¿hay grupo? | Vivo en la [dato quitado], ¿hay grupo?",
        "Es el domingo 10 de enero a las 10? | Es el domingo 10 de enero a las 10?",
        "¿Cómo entro al grupo 3? | ¿Cómo entro al grupo 3?"})
    void whatTellsWhoSomeoneIsNeverLeavesTheChurch(String written, String sent) {
        assertThat(new Question(written).forCompany()).isEqualTo(sent);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ya no quiero vivir", "Pienso en el SUICIDIO", "mi esposo me pega",
        "Alguien abusó de mi hija", "Mi papá no respira", "quiero hacerme daño", "Hay violencia en mi casa"})
    void whoIsInDangerIsNotSentToAMachine(String text) {
        assertThat(new Question(text).speaksOfDanger()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"¿A qué hora es el culto?", "¿Cómo pido oración?", "¿Cómo denuncio un anuncio?",
        "¿Me puedo pegar a un viaje?"})
    void anythingElseIs(String text) {
        assertThat(new Question(text).speaksOfDanger()).isFalse();
    }

    @Test
    void aQuestionHasASize() {
        for (final String wrong : new String[]{null, "", "hola", "a".repeat(Question.MAX + 1)}) {
            assertThatThrownBy(() -> new Question(wrong)).isInstanceOf(AssistantException.class);
        }
    }

    @Test
    void theCostIsTheOneThatEachCompanyPublishes() {
        final AssistantModel claude = AssistantModel.CLAUDE_HAIKU;
        assertThat(claude.cost(new Tokens(1000, 20_000, 3000, 200), TUESDAY_NOON))
                .isEqualTo(100_000 + 200_000 + 375_000 + 100_000);
        assertThat(claude.cost(new Tokens(100_001, 0, 0, 0), TUESDAY_NOON)).isEqualTo(5 * 10_000_100L);
        final AssistantModel deepSeek = AssistantModel.DEEPSEEK_FLASH;
        final long usual = 150_000_000;
        assertThat(deepSeek.cost(MILLION_READ, TUESDAY_NOON)).isEqualTo(usual);
        assertThat(deepSeek.cost(MILLION_READ, Instant.parse("2026-12-29T02:00:00Z"))).isEqualTo(2 * usual);
        assertThat(deepSeek.cost(MILLION_READ, Instant.parse("2026-12-29T09:59:00Z"))).isEqualTo(2 * usual);
        assertThat(deepSeek.cost(MILLION_READ, Instant.parse("2026-12-29T00:30:00Z"))).isEqualTo(usual);
        assertThat(deepSeek.cost(MILLION_READ, Instant.parse("2026-12-29T04:30:00Z"))).isEqualTo(usual);
        assertThat(deepSeek.cost(MILLION_READ, Instant.parse("2026-12-26T02:00:00Z"))).isEqualTo(usual);
        assertThat(deepSeek.cost(new Tokens(0, 1_000_000, 0, 1_000_000), TUESDAY_NOON)).isEqualTo(603_000_000);
    }

    @Test
    void whatIsReservedIsNeverLessThanWhatIsPaid() {
        final Tokens used = new Tokens(0, 0, 50_000, 3000);
        for (final AssistantModel each : AssistantModel.values()) {
            assertThat(each.atMost(100_000, 3000))
                    .isGreaterThanOrEqualTo(each.cost(used, Instant.parse("2026-12-29T02:00:00Z")));
            assertThat(each.company() + each.title() + each.id()).doesNotContain("null");
        }
    }

    @Test
    void theMonthHasALimit() {
        assertThat(SETTINGS.allows(9_000_000_000L, 1_000_000_000L)).isTrue();
        assertThat(SETTINGS.allows(9_000_000_000L, 1_000_000_001L)).isFalse();
        assertThat(SETTINGS.change(true, AssistantModel.DEEPSEEK_FLASH, 5, 1))
                .isEqualTo(new AssistantSettings(true, AssistantModel.DEEPSEEK_FLASH, 5, 2));
        assertThatThrownBy(() -> SETTINGS.change(true, AssistantModel.CLAUDE_HAIKU, 5, 2))
                .isInstanceOf(AssistantException.class);
        for (final int wrong : new int[]{0, 101}) {
            assertThatThrownBy(() -> SETTINGS.change(true, AssistantModel.CLAUDE_HAIKU, wrong, 1))
                    .isInstanceOf(AssistantException.class);
        }
    }

    @Test
    void aPersonAnswersOnce() {
        final UUID officer = UUID.randomUUID();
        final Request request = Request.open(UUID.randomUUID(), UUID.randomUUID(), new Question("¿Hay bautismos?"),
                TUESDAY_NOON);
        for (final String wrong : new String[]{null, " ", "a".repeat(1001)}) {
            assertThatThrownBy(() -> request.answer(wrong, officer, 1, TUESDAY_NOON))
                    .isInstanceOf(AssistantException.class);
        }
        assertThatThrownBy(() -> request.answer("Sí", officer, 2, TUESDAY_NOON))
                .isInstanceOf(AssistantException.class);
        final Request answered = request.answer(" Sí, en marzo ", officer, 1, TUESDAY_NOON);
        assertThat(answered.answer()).isEqualTo("Sí, en marzo");
        assertThat(answered.status()).isEqualTo(Request.Status.ANSWERED);
        assertThatThrownBy(() -> answered.answer("No", officer, 2, TUESDAY_NOON))
                .isInstanceOf(AssistantException.class);
    }
}
