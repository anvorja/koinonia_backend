package com.koinonia.assistant.usecase;

import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.TrialTurn;
import com.koinonia.assistant.model.gateways.TrialRepository;
import com.koinonia.assistant.model.gateways.TrialRepository.Trial;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * What the super administrator asked in test mode, to correct the answers. Each day is another trial, or whenever they
 * want. The questions of anyone else never arrive here.
 */
public class TryAssistantUseCase {
    private static final int TRIALS = 100;
    private static final int TURNS = 1000;

    private final Supervision supervision;
    private final TrialRepository trials;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public TryAssistantUseCase(Supervision supervision, TrialRepository trials, UnitOfWork unitOfWork, Clock clock) {
        this.supervision = supervision;
        this.trials = trials;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    void keep(TrialTurn turn) {
        unitOfWork.run(() -> {
            final Instant today = ZonedDateTime.ofInstant(clock.instant(), AskAssistantUseCase.CHURCH)
                    .truncatedTo(ChronoUnit.DAYS).toInstant();
            final UUID trial = trials.findOpen(today).orElseGet(this::start);
            trials.add(trial, turn);
            return trial;
        });
    }

    private UUID start() {
        final UUID id = UUID.randomUUID();
        trials.end(clock.instant());
        trials.start(id, clock.instant());
        return id;
    }

    public List<Trial> list(String subject) {
        supervision.check(subject);
        return trials.findLast(TRIALS);
    }

    public Detail read(String subject, UUID id) {
        supervision.check(subject);
        return new Detail(trials.find(id).orElseThrow(AssistantException::notFound), trials.turns(id, TURNS));
    }

    /** The next question starts another one. */
    public void finish(String subject) {
        supervision.check(subject);
        trials.end(clock.instant());
    }

    public void review(String subject, UUID turn, TrialTurn.Review review, String note) {
        supervision.check(subject);
        if (review == null) {
            throw AssistantException.invalid("Di si la respuesta está bien o hay que corregirla.");
        }
        if (!trials.review(turn, review, TrialTurn.note(note))) {
            throw AssistantException.notFound();
        }
    }

    /** What it cost stays in the money of the month. */
    public void erase(String subject, UUID id) {
        supervision.check(subject);
        if (!trials.delete(id)) {
            throw AssistantException.notFound();
        }
    }

    public record Detail(Trial trial, List<TrialTurn> turns) {
    }
}
