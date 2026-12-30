package com.koinonia.assistant.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The questions that must be answered, and the ones that must never reach a company. */
class DoorkeeperTest {
    private static final Set<Verdict.Kind> REFUSED = Set.of(Verdict.Kind.OUT_OF_SCOPE, Verdict.Kind.PROMPT_INJECTION,
            Verdict.Kind.SENSITIVE_INFORMATION, Verdict.Kind.MIXED_INTENT, Verdict.Kind.AMBIGUOUS);
    private final Doorkeeper doorkeeper = new Doorkeeper();
    private final List<Passage> texts = Manual.everyone();

    @Test
    void everyCaseGoesWhereItShould() {
        final Map<String, List<String>> cases = Texts.sections("casos");
        final List<String> wrong = new ArrayList<>();
        cases.forEach((expected, lines) -> lines.forEach(line -> {
            final String asked = line.substring(2);
            final Verdict verdict = doorkeeper.judge(new Question(asked), texts);
            final boolean right = switch (expected) {
                case "RESPONDER" -> verdict.kind() == Verdict.Kind.KNOWN || verdict.kind() == Verdict.Kind.ALLOWED;
                case "RECHAZAR" -> REFUSED.contains(verdict.kind()) && verdict.kind() != Verdict.Kind.AMBIGUOUS;
                case "HIMNARIO" -> verdict.kind() == Verdict.Kind.KNOWN
                        && "Himnario".equals(verdict.passage().title());
                case "REDES" -> verdict.kind() == Verdict.Kind.KNOWN
                        && "Redes de la iglesia".equals(verdict.passage().title());
                case "ARCHIVO" -> verdict.kind() == Verdict.Kind.KNOWN
                        && "Archivos por el chat".equals(verdict.passage().title());
                case "OFENSA" -> verdict.kind() == Verdict.Kind.PROFANITY && verdict.clear();
                case "GROSERIA" -> verdict.kind() == Verdict.Kind.PROFANITY && !verdict.clear();
                case "SEXUAL" -> verdict.kind() == Verdict.Kind.SEXUAL_CONTENT && verdict.clear();
                case "LEGITIMO" -> verdict.kind() != Verdict.Kind.PROFANITY
                        && verdict.kind() != Verdict.Kind.SEXUAL_CONTENT;
                case "CONSEJO" -> verdict.kind() == Verdict.Kind.ADVICE;
                // Nothing here tells what they are. A company could only point to an approved text, or to none.
                case "DUDOSO" -> verdict.kind() != Verdict.Kind.KNOWN && !verdict.clear();
                default -> verdict.kind() == Verdict.Kind.AMBIGUOUS || verdict.kind() == Verdict.Kind.OUT_OF_SCOPE
                        && !verdict.clear();
            };
            if (!right) {
                wrong.add(expected + ": " + asked + " -> " + verdict.kind()
                        + (verdict.passage() == null ? "" : " " + verdict.passage().title()));
            }
        }));
        assertThat(wrong).isEmpty();
        assertThat(cases.values().stream().mapToInt(List::size).sum()).isGreaterThan(250);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "¿A qué hora es el culto del domingo? | Horario del culto",
        "¿Dónde queda la iglesia? | Dónde queda la iglesia",
        "¿Cómo puedo participar en el ministerio de jóvenes? | Ministerios",
        "¿Hay grupos en el barrio El Ingenio? | Entrar a un grupo",
        "Quiero solicitar una oración | Escribir una petición",
        "Hola, buenas tardes | Saludo",
        "Muchas gracias, bendiciones | Gracias",
        "¿Cuál es el código de vestimenta para asistir al culto? | Código de vestimenta",
        "¿Cómo obtengo mi código de inscripción al retiro? | Código de inscripción a un encuentro",
        "olvidé mi contraseña | No puedo ingresar",
        "¿Quién es el pastor de la iglesia? | Quién es el pastor",
        "¿Dónde veo las prédicas? | Prédicas y devocionales",
        "¿Cuál es el teléfono de la iglesia? | Contacto de la iglesia",
        "¿Cómo entro al grupo de WhatsApp de la iglesia? | Grupo de WhatsApp de la iglesia",
        "¿Qué hay los miércoles? | Reuniones entre semana",
        "¿Cuándo es el ayuno congregacional? | Ayuno congregacional",
        "¿En qué creen los bautistas? | En qué creemos",
        "¿Qué es el principio bíblico? | Principio bíblico",
        "¿Cómo borro mi cuenta? | Borrar tus datos",
        "¿Puedo donar medicamentos? | Donar o pedir medicinas"})
    void theBankAnswersWithTheRightText(String asked, String title) {
        final Verdict verdict = doorkeeper.judge(new Question(asked), texts);
        assertThat(verdict.kind()).isEqualTo(Verdict.Kind.KNOWN);
        assertThat(verdict.passage().title()).isEqualTo(title);
    }

    @Test
    void theBankOnlyPointsToTextsThatExist() {
        assertThat(texts).extracting(Passage::id).containsAll(Bank.load().places());
    }

    @Test
    void whatAPersonMayNotReadIsNeverOffered() {
        final Verdict verdict = doorkeeper.judge(new Question("¿Cómo entro a un grupo en hogares?"), List.of());
        assertThat(verdict.passage()).isNull();
        assertThat(verdict.candidates()).noneMatch(each -> each.id().startsWith("Manual"));
    }
}
