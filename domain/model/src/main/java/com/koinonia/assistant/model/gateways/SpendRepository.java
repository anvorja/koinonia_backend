package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Reply;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** What the questions cost. It says neither who asked nor what. */
public interface SpendRepository {
    long since(Instant start);

    /** Written before asking, with the most that it may cost. */
    void reserve(UUID id, AssistantModel model, long cost, Instant at);

    void settle(UUID id, Reply reply, long cost);

    List<Day> daily(Instant since);

    /** @param useless questions paid without getting an answer */
    record Day(LocalDate day, AssistantModel model, int questions, int useless, long read, long written, long cost) {
    }
}
