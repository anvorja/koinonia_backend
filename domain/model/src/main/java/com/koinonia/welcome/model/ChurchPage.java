package com.koinonia.welcome.model;

import java.time.LocalDate;
import java.util.List;

/**
 * What the office keeps up to date about the church.
 *
 * @param texts    one of each topic, in order
 * @param closures the ones that have not ended, the nearest first
 */
public record ChurchPage(List<ChurchText> texts, OfficeWeek week, List<OfficeClosure> closures) {
    public ChurchPage {
        texts = List.copyOf(texts);
        closures = List.copyOf(closures);
    }

    public String text(ChurchTopic topic) {
        return texts.stream().filter(each -> each.topic() == topic).map(ChurchText::body).findFirst().orElse("");
    }

    public boolean isClosed(LocalDate today) {
        return closures.stream().anyMatch(each -> each.covers(today));
    }
}
