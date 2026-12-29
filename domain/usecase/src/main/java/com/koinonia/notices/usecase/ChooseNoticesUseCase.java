package com.koinonia.notices.usecase;

import com.koinonia.access.People;
import com.koinonia.notices.NoticeTopic;
import com.koinonia.notices.model.gateways.SilencedTopicRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Each person decides which notices reach their phones. */
public class ChooseNoticesUseCase {
    private final People people;
    private final SilencedTopicRepository silenced;

    public ChooseNoticesUseCase(People people, SilencedTopicRepository silenced) {
        this.people = people;
        this.silenced = silenced;
    }

    public List<Choice> choices(String subject) {
        final Set<NoticeTopic> off = silenced.findByAccount(people.caller(subject).id());
        return Arrays.stream(NoticeTopic.values()).map(topic -> new Choice(topic, !off.contains(topic))).toList();
    }

    public void choose(String subject, NoticeTopic topic, boolean on) {
        final UUID caller = people.caller(subject).id();
        if (on) {
            silenced.allow(caller, topic);
        } else {
            silenced.silence(caller, topic);
        }
    }

    public record Choice(NoticeTopic topic, boolean on) {
    }
}
