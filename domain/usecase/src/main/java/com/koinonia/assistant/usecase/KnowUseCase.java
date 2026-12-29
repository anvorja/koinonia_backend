package com.koinonia.assistant.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.Handbook;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Question;
import com.koinonia.assistant.model.Rules;
import com.koinonia.events.Agenda;
import com.koinonia.privacy.PolicyText;
import com.koinonia.welcome.WelcomeTexts;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Gathers what a company may read to answer someone: only what that person could already read, and never anything about
 * a person.
 */
public class KnowUseCase {
    private static final DateTimeFormatter WHEN = DateTimeFormatter
            .ofPattern("EEEE d 'de' MMMM 'de' yyyy, h:mm a", Locale.forLanguageTag("es-CO"))
            .withZone(ZoneId.of("America/Bogota"));

    private final Rules rules = Rules.load();
    private final Handbook handbook;
    private final WelcomeTexts welcome;
    private final PolicyText policy;
    private final Agenda agenda;
    private final CommunityAccess communityAccess;
    private final Clock clock;

    public KnowUseCase(Handbook handbook, WelcomeTexts welcome, PolicyText policy, Agenda agenda,
                       CommunityAccess communityAccess, Clock clock) {
        this.handbook = handbook;
        this.welcome = welcome;
        this.policy = policy;
        this.agenda = agenda;
        this.communityAccess = communityAccess;
        this.clock = clock;
    }

    /** What changes less goes first, because the companies charge less for what they read again. */
    Prompt prompt(String subject, Question question) {
        final String stable = Stream.of(Stream.of(rules.rules(), part("La iglesia", rules.church())),
                handbook.read(subject).stream().map(each -> part("Manual: " + each.title(), each.text())),
                welcome.approved().stream().map(each -> part("Primeros Pasos: " + each.title(), each.body())),
                policy.inForce().stream().map(text -> part("Política de datos", text)))
                .flatMap(each -> each).collect(Collectors.joining("\n\n"));
        return new Prompt(stable, part("Agenda", agenda(communityAccess.canRead(subject))),
                "<pregunta>" + question.forCompany().replace('<', ' ').replace('>', ' ') + "</pregunta>");
    }

    private String agenda(boolean community) {
        final List<Agenda.Announcement> events = agenda.announced(community);
        return "Hoy es " + when(clock.instant()) + ".\n" + (events.isEmpty() ? "No hay encuentros publicados."
                : events.stream().map(KnowUseCase::line).collect(Collectors.joining("\n")));
    }

    private static String line(Agenda.Announcement event) {
        return "- " + Stream.of(event.title(), when(event.startsAt()), event.place(), event.about())
                .filter(each -> each != null && !each.isBlank()).collect(Collectors.joining(". "));
    }

    private static String when(Instant moment) {
        return WHEN.format(moment);
    }

    private static String part(String title, String text) {
        return "# " + title + "\n" + text;
    }
}
