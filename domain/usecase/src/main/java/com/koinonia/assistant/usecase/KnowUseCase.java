package com.koinonia.assistant.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.Handbook;
import com.koinonia.assistant.model.Passage;
import com.koinonia.events.Agenda;
import com.koinonia.privacy.PolicyText;
import com.koinonia.welcome.ChurchFacts;
import com.koinonia.welcome.WelcomeTexts;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Gathers what a company may read to answer someone: only what that person could already read, and never anything about
 * a person.
 */
public class KnowUseCase {
    private static final String MANUAL = "Manual";
    private static final String WELCOME = "Primeros Pasos";
    private static final String POLICY = "Política de datos";
    private static final String AGENDA = "Agenda";
    private static final String FACTS = "Iglesia";
    private static final String CHURCH = "La iglesia";
    private static final DateTimeFormatter WHEN = DateTimeFormatter
            .ofPattern("EEEE d 'de' MMMM 'de' yyyy, h:mm a", Locale.forLanguageTag("es-CO"))
            .withZone(ZoneId.of("America/Bogota"));

    private final Handbook handbook;
    private final WelcomeTexts welcome;
    private final ChurchFacts church;
    private final PolicyText policy;
    private final Agenda agenda;
    private final CommunityAccess communityAccess;

    public KnowUseCase(Handbook handbook, WelcomeTexts welcome, ChurchFacts church, PolicyText policy,
                       Agenda agenda, CommunityAccess communityAccess) {
        this.handbook = handbook;
        this.welcome = welcome;
        this.church = church;
        this.policy = policy;
        this.agenda = agenda;
        this.communityAccess = communityAccess;
    }

    /** What this person may read today, each text on its own. */
    List<Passage> texts(String subject) {
        return Stream.of(
                handbook.read(subject).stream().flatMap(chapter -> chapter.topics().stream().map(topic ->
                        Passage.of(MANUAL, chapter.title(), topic.title(), MANUAL + ": " + chapter.title(),
                                topic.text()))),
                welcome.approved().stream().map(each ->
                        Passage.of(WELCOME, CHURCH, each.title(), WELCOME, each.body())),
                church.today().stream().map(each ->
                        Passage.of(FACTS, CHURCH, each.title(), WELCOME, each.text())),
                policy.inForce().stream().flatMap(text -> Arrays.stream(text.split("\\n\\n")))
                        .map(part -> part.split("\\n", 2)).filter(part -> part.length == 2)
                        .map(part -> Passage.of(POLICY, CHURCH, part[0], POLICY, part[1])),
                Stream.of(Passage.of(AGENDA, CHURCH, "Próximos encuentros", AGENDA,
                        agenda(communityAccess.canRead(subject)))))
                .flatMap(each -> each).toList();
    }

    private String agenda(boolean community) {
        final List<Agenda.Announcement> events = agenda.announced(community);
        return events.isEmpty() ? "No hay encuentros publicados. El culto es los domingos a las 10:30 de la mañana."
                : events.stream().map(KnowUseCase::line).collect(Collectors.joining("\n"));
    }

    private static String line(Agenda.Announcement event) {
        return "- " + Stream.of(event.title(), when(event.startsAt()), event.place(), event.about())
                .filter(each -> each != null && !each.isBlank()).collect(Collectors.joining(". "));
    }

    private static String when(Instant moment) {
        return WHEN.format(moment);
    }
}
