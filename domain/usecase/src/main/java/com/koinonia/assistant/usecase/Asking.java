package com.koinonia.assistant.usecase;

import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Question;
import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.TrialTurn;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One question while it is answered: where it is counted depends on who asks. */
final class Asking {
    private final UUID caller;
    private final boolean tester;
    private final GuardAssistantUseCase guard;
    private final Instant start;
    private final List<Tally> counted = new ArrayList<>();
    private Duration company = Duration.ZERO;
    private AssistantModel model;
    private long cost;

    Asking(UUID caller, boolean tester, GuardAssistantUseCase guard, Instant start) {
        this.caller = caller;
        this.tester = tester;
        this.guard = guard;
        this.start = start;
    }

    UUID caller() {
        return caller;
    }

    boolean tester() {
        return tester;
    }

    /** The trials have their own totals, so those of the church say only what people ask. */
    void count(Tally what) {
        if (tester) {
            counted.add(what);
        } else {
            guard.count(what);
        }
    }

    void took(Duration time) {
        company = time;
        count(Tally.COMPANY);
        if (!tester) {
            guard.count(Tally.COMPANY_TIME, time.toMillis());
        }
    }

    void costs(AssistantModel chosen, long most) {
        model = chosen;
        cost = most;
    }

    TrialTurn turn(Question question, Answer answer) {
        return turn(question, answer.kind(), answer.text(), answer.source());
    }

    TrialTurn stopped(Question question, String why) {
        return turn(question, null, why, null);
    }

    private TrialTurn turn(Question question, Answer.Kind kind, String answer, String source) {
        return new TrialTurn(UUID.randomUUID(), start, question.text(), kind, answer, source, counted, company, model,
                cost, TrialTurn.Review.PENDING, null);
    }
}
