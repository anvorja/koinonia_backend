package com.koinonia.welcome.usecase;

import com.koinonia.welcome.ChurchFacts;
import com.koinonia.welcome.model.ChurchPage;
import com.koinonia.welcome.model.ChurchTopic;
import com.koinonia.welcome.model.OfficeClosure;
import com.koinonia.welcome.model.gateways.ChurchPageRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ReadChurchUseCase implements ChurchFacts {
    static final ZoneId CALI = ZoneId.of("America/Bogota");
    private static final String CALL = "teléfono (602) 883 1196, WhatsApp +57 318 707 0519";

    private final ChurchPageRepository church;
    private final Clock clock;

    public ReadChurchUseCase(ChurchPageRepository church, Clock clock) {
        this.church = church;
        this.clock = clock;
    }

    public Today read() {
        final LocalDate today = LocalDate.now(clock.withZone(CALI));
        final ChurchPage page = church.find(today);
        return new Today(page, today);
    }

    @Override
    public List<Fact> today() {
        final Today today = read();
        final ChurchPage page = today.page();
        return List.of(
                new Fact("Misión y visión", said(Stream.of(ChurchTopic.MISSION, ChurchTopic.VISION)
                        .filter(topic -> !page.text(topic).isEmpty())
                        .map(topic -> topic.title() + ": " + page.text(topic)).collect(Collectors.joining("\n")),
                        "Aquí todavía no tengo escritas la misión y la visión.")),
                new Fact("Historia de la iglesia", said(page.text(ChurchTopic.HISTORY),
                        "Aquí todavía no tengo escrita la historia de la iglesia.")),
                new Fact("Ministerios de la iglesia", said(page.text(ChurchTopic.MINISTRIES),
                        "Aquí todavía no tengo la lista de los ministerios.")
                        + "\nEn «Voluntariado» ves en cuáles se necesita ayuda y puedes ofrecerte. En «Agenda» "
                        + "están los encuentros de cada uno."),
                new Fact("Transmisión del culto", page.text(ChurchTopic.LIVE).isEmpty()
                        ? "No tengo confirmado si el culto se transmite en vivo. Las prédicas están en el "
                        + "Facebook de la iglesia: https://www.facebook.com/pibcali/" : page.text(ChurchTopic.LIVE)),
                new Fact("Horario de la secretaría", office(page)));
    }

    private static String said(String text, String nothing) {
        return text.isEmpty() ? nothing + " Pregunta en la secretaría o a un pastor." : text;
    }

    private static String office(ChurchPage page) {
        final Stream<String> closed = page.closures().stream().map(ReadChurchUseCase::line);
        final Stream<String> week = page.week().lines().isEmpty()
                ? Stream.of("La secretaría todavía no ha publicado su horario.")
                : Stream.concat(Stream.of("Horario normal de la secretaría:"),
                        page.week().lines().stream().map(each -> each.days() + ": " + each.time() + "."));
        return Stream.of(closed, week, Stream.of("Para confirmar, llama o escribe: " + CALL + "."))
                .flatMap(each -> each).collect(Collectors.joining("\n"));
    }

    private static String line(OfficeClosure closure) {
        return closure.text() + (closure.reason().isEmpty() ? "" : " Motivo: " + closure.reason() + ".");
    }

    public record Today(ChurchPage page, LocalDate date) {
        /** The office does not attend today, although its week says so. */
        public boolean closed() {
            return page.isClosed(date);
        }
    }
}
