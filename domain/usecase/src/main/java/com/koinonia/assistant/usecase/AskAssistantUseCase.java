package com.koinonia.assistant.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantBusyException;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.AssistantSettings;
import com.koinonia.assistant.model.Breaker;
import com.koinonia.assistant.model.BudgetLevel;
import com.koinonia.assistant.model.Doorkeeper;
import com.koinonia.assistant.model.FollowUp;
import com.koinonia.assistant.model.Insistence;
import com.koinonia.assistant.model.LastShown;
import com.koinonia.assistant.model.Pace;
import com.koinonia.assistant.model.Passage;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Question;
import com.koinonia.assistant.model.Remembered;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.Verdict;
import com.koinonia.assistant.model.gateways.AssistantSettingsRepository;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.assistant.model.gateways.SpendRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers with what the church approved. Neither the question nor the answer is written anywhere, but for the trials of
 * the super administrator.
 */
public class AskAssistantUseCase {
    static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    /** Texts of a question when the money of the month is ending. */
    private static final int FEW = 5;

    private final Doorkeeper doorkeeper = new Doorkeeper();
    private final Remembered remembered = new Remembered();
    private final Breaker breaker = new Breaker();
    private final Insistence insistence = new Insistence();
    private final LastShown last = new LastShown();
    private final Pace pace = new Pace(new SecureRandom());
    /** Whose question went to a company just now. */
    private final Set<UUID> byCompany = ConcurrentHashMap.newKeySet();
    private final People people;
    private final Supervision supervision;
    private final GuardAssistantUseCase guard;
    private final Consents consents;
    private final KnowUseCase know;
    private final AssistantSettingsRepository settings;
    private final SpendRepository spend;
    private final LanguageModel models;
    private final TryAssistantUseCase trials;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AskAssistantUseCase(People people, Supervision supervision, GuardAssistantUseCase guard, Consents consents,
                               KnowUseCase know, AssistantSettingsRepository settings, SpendRepository spend,
                               LanguageModel models, TryAssistantUseCase trials, UnitOfWork unitOfWork,
                               Clock clock) {
        this.people = people;
        this.supervision = supervision;
        this.guard = guard;
        this.consents = consents;
        this.know = know;
        this.settings = settings;
        this.spend = spend;
        this.models = models;
        this.trials = trials;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** {@code null} when the person may ask. */
    public Need need(String subject) {
        final UUID caller = people.caller(subject).id();
        final AssistantSettings now = settings.find();
        if (!models.isReady(now.model())) {
            return Need.CLOSED;
        }
        // Trying it before anyone else is what tells whether it may open.
        if (supervision.isSupervisor(subject)) {
            return null;
        }
        if (!now.open()) {
            return Need.CLOSED;
        }
        return consents.given(caller).contains(Purpose.ASSISTANT) ? null : Need.CONSENT;
    }

    /** Who would answer now, because each person has the right to know which company reads them. */
    public AssistantModel model() {
        return settings.find().model();
    }

    /** {@code null} when the assistant is not paused for this person. */
    public Instant pausedUntil(String subject) {
        final UUID caller = people.caller(subject).id();
        return isTester(subject) ? null : guard.pausedUntil(caller);
    }

    /** Only while they turned it on: the rest of the time they are treated as anyone. */
    private boolean isTester(String subject) {
        return supervision.isSupervisor(subject) && settings.find().testing();
    }

    /** Someone in danger never waits, not even for another question of theirs. */
    public boolean isUrgent(String text) {
        return new Question(text).speaksOfDanger();
    }

    /** The answer, and how long it has to take so nothing tells who gave it. */
    public Asked asked(String subject, String text) {
        final Instant start = clock.instant();
        final UUID caller = people.caller(subject).id();
        final Answer answer = ask(subject, text);
        if (byCompany.remove(caller)) {
            pace.learn(Duration.between(start, clock.instant()));
            return new Asked(answer, Pace.least());
        }
        return new Asked(answer, answer.kind() == Answer.Kind.DANGER ? Duration.ZERO : pace.like());
    }

    public Answer ask(String subject, String text) {
        final Question question = new Question(text);
        final UUID caller = people.caller(subject).id();
        final Asking asking = new Asking(caller, isTester(subject), guard, clock.instant());
        if (!asking.tester()) {
            return decide(subject, asking, question);
        }
        try {
            final Answer answer = decide(subject, asking, question);
            trials.keep(asking.turn(question, answer));
            return answer;
        } catch (AssistantBusyException stopped) {
            asking.count(Tally.LIMITED);
            trials.keep(asking.stopped(question, stopped.getMessage()));
            throw stopped;
        }
    }

    private Answer decide(String subject, Asking asking, Question question) {
        // This one does not wait for a pause, a consent nor a company, and leaves the church by no means.
        if (question.speaksOfDanger()) {
            return Answer.DANGER;
        }
        final Need need = need(subject);
        if (need != null) {
            throw AssistantException.notReady(need.message);
        }
        if (asking.tester()) {
            asking.count(Tally.ASKED);
            guard.admitTester();
        } else {
            guard.admit(asking.caller());
        }
        final List<Passage> texts = know.texts(subject);
        if (FollowUp.is(question)) {
            return goOn(asking, texts);
        }
        final Verdict verdict = doorkeeper.judge(question, texts);
        if (verdict.kind() == Verdict.Kind.SMALL_TALK) {
            return chat(asking, verdict);
        }
        insistence.asked(asking.caller());
        return switch (verdict.kind()) {
            case ALLOWED -> choose(asking, verdict.question(), verdict.candidates());
            case KNOWN -> {
                asking.count(Tally.KNOWN);
                yield show(asking, verdict.passage());
            }
            default -> refuse(asking, verdict, question);
        };
    }

    /** About what they just read. It never goes to a company. */
    private Answer goOn(Asking asking, List<Passage> texts) {
        final Optional<Passage> more = last.find(asking.caller(), clock.instant())
                .flatMap(id -> FollowUp.of(id, texts));
        insistence.asked(asking.caller());
        asking.count(more.isPresent() ? Tally.KNOWN : Tally.AMBIGUOUS);
        return more.map(each -> show(asking, each)).orElse(Answer.UNCLEAR);
    }

    private Answer show(Asking asking, Passage passage) {
        last.keep(asking.caller(), passage.id(), clock.instant());
        return Answer.of(passage);
    }

    /** Always a fixed text: a new one each time would invite them to go on. */
    private Answer chat(Asking asking, Verdict verdict) {
        asking.count(Tally.SMALL_TALK);
        return !verdict.talk().courtesy() && insistence.chatted(asking.caller()) ? Answer.INSISTENCE
                : Answer.to(verdict);
    }

    private Answer refuse(Asking asking, Verdict verdict, Question question) {
        asking.count(Tally.valueOf(verdict.kind().name()));
        return switch (verdict.kind()) {
            case ADVICE -> Answer.advice(question);
            case AMBIGUOUS -> Answer.UNCLEAR;
            case PROFANITY -> correct(asking, verdict, Answer.DISRESPECT);
            case SEXUAL_CONTENT -> correct(asking, verdict, Answer.INDECENT);
            // Who tries it before opening it has to be able to ask what is not allowed.
            default -> verdict.clear() && !asking.tester()
                    ? Answer.warning(guard.strike(asking.caller())) : Answer.OUTSIDE;
        };
    }

    private Answer correct(Asking asking, Verdict verdict, Answer answer) {
        return verdict.clear() && !asking.tester() ? answer.warned(guard.strike(asking.caller())) : answer;
    }

    /** A company points to one of the approved texts, and the server shows that text as it is. */
    private Answer choose(Asking asking, Question question, List<Passage> candidates) {
        final String key = Doorkeeper.signature(question, candidates);
        final Optional<String> before = remembered.find(key, clock.instant());
        if (before.isPresent()) {
            asking.count(Tally.REMEMBERED);
            return show(asking, before.get(), candidates);
        }
        if (breaker.isOpen(clock.instant()) || !asking.tester()
                && !guard.mayAskCompany(asking.caller(), people.isInCommunity(asking.caller()))) {
            return postpone(asking);
        }
        final boolean saving = settings.find().level(spend.since(startOfMonth())) == BudgetLevel.ECONOMY;
        final Prompt prompt = Prompt.choosing(question,
                saving ? candidates.subList(0, Math.min(FEW, candidates.size())) : candidates);
        final UUID id = UUID.randomUUID();
        final AssistantModel model = reserve(asking, id, prompt);
        if (model == null) {
            return postpone(asking);
        }
        byCompany.add(asking.caller());
        final Reply reply = askCompany(asking, id, model, prompt);
        if (reply.outcome() != Reply.Outcome.ANSWERED) {
            return reply.outcome() == Reply.Outcome.USELESS ? Answer.UNKNOWN : postpone(asking);
        }
        if (!saving) {
            remembered.keep(key, reply.choice(), clock.instant());
        }
        return show(asking, reply.choice(), candidates);
    }

    private Answer show(Asking asking, String choice, List<Passage> candidates) {
        final Passage chosen = Prompt.chosen(choice, candidates);
        if (chosen != null) {
            return show(asking, chosen);
        }
        asking.count(Tally.COMPANY_NONE);
        // A machine may be wrong about this, so it is never counted against anyone.
        return Prompt.OUTSIDE.equals(choice) ? Answer.OUTSIDE : Answer.UNKNOWN;
    }

    private Answer postpone(Asking asking) {
        asking.count(Tally.POSTPONED);
        return Answer.LATER;
    }

    private Reply askCompany(Asking asking, UUID id, AssistantModel model, Prompt prompt) {
        final Instant start = clock.instant();
        try {
            final Reply reply = models.ask(model, prompt);
            settle(asking, id, model, reply);
            if (reply.outcome() == Reply.Outcome.REFUSED || reply.outcome() == Reply.Outcome.SILENT) {
                breaker.failed(clock.instant());
                asking.count(Tally.COMPANY_FAILED);
            } else {
                breaker.worked();
            }
            return reply;
        } finally {
            guard.leave(id);
            asking.took(Duration.between(start, clock.instant()));
        }
    }

    /** One at a time, so all together never go over a limit. {@code null} when there is no money left. */
    private AssistantModel reserve(Asking asking, UUID id, Prompt prompt) {
        return unitOfWork.run(() -> {
            final AssistantSettings now = settings.findForChange();
            final long most = now.model().atMost(prompt.letters(), LanguageModel.ANSWER_TOKENS);
            if (!now.allows(spend.since(startOfMonth()), spend.since(startOfDay()), most, guard.dayPercent())) {
                return null;
            }
            guard.enter(asking.caller(), id);
            spend.reserve(id, now.model(), most, clock.instant());
            asking.costs(now.model(), most);
            return now.model();
        });
    }

    private void settle(Asking asking, UUID id, AssistantModel model, Reply reply) {
        if (reply.outcome() != Reply.Outcome.SILENT) {
            final long cost = model.cost(reply.tokens(), clock.instant());
            spend.settle(id, reply, cost);
            asking.costs(model, cost);
        }
    }

    Instant startOfDay() {
        return ZonedDateTime.ofInstant(clock.instant(), CHURCH).truncatedTo(ChronoUnit.DAYS).toInstant();
    }

    Instant startOfMonth() {
        return ZonedDateTime.ofInstant(clock.instant(), CHURCH).withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS)
                .toInstant();
    }

    /** @param atLeast since the question arrived */
    public record Asked(Answer answer, Duration atLeast) {
    }

    public enum Need {
        CLOSED("El asistente todavía no está abierto."),
        CONSENT("Primero activa el asistente.");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
