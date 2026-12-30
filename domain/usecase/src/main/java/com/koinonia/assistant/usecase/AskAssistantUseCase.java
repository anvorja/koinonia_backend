package com.koinonia.assistant.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.Answer;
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

/** Answers with what the church approved. Neither the question nor the answer is written anywhere. */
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
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AskAssistantUseCase(People people, Supervision supervision, GuardAssistantUseCase guard, Consents consents,
                               KnowUseCase know, AssistantSettingsRepository settings, SpendRepository spend,
                               LanguageModel models, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.supervision = supervision;
        this.guard = guard;
        this.consents = consents;
        this.know = know;
        this.settings = settings;
        this.spend = spend;
        this.models = models;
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
        // This one does not wait for a pause, a consent nor a company, and leaves the church by no means.
        if (question.speaksOfDanger()) {
            return Answer.DANGER;
        }
        final Need need = need(subject);
        if (need != null) {
            throw AssistantException.notReady(need.message);
        }
        final boolean tester = isTester(subject);
        if (tester) {
            guard.admitTester();
        } else {
            guard.admit(caller);
        }
        final List<Passage> texts = know.texts(subject);
        if (FollowUp.is(question)) {
            return goOn(caller, texts);
        }
        final Verdict verdict = doorkeeper.judge(question, texts);
        if (verdict.kind() == Verdict.Kind.SMALL_TALK) {
            return chat(caller, verdict);
        }
        insistence.asked(caller);
        return switch (verdict.kind()) {
            case ALLOWED -> choose(caller, tester, verdict.question(), verdict.candidates());
            case KNOWN -> {
                guard.count(Tally.KNOWN);
                yield show(caller, verdict.passage());
            }
            default -> refuse(caller, tester, verdict, question);
        };
    }

    /** About what they just read. It never goes to a company. */
    private Answer goOn(UUID caller, List<Passage> texts) {
        final Optional<Passage> more = last.find(caller, clock.instant()).flatMap(id -> FollowUp.of(id, texts));
        insistence.asked(caller);
        guard.count(more.isPresent() ? Tally.KNOWN : Tally.AMBIGUOUS);
        return more.map(each -> show(caller, each)).orElse(Answer.UNCLEAR);
    }

    private Answer show(UUID caller, Passage passage) {
        last.keep(caller, passage.id(), clock.instant());
        return Answer.of(passage);
    }

    /** Always a fixed text: a new one each time would invite them to go on. */
    private Answer chat(UUID caller, Verdict verdict) {
        guard.count(Tally.SMALL_TALK);
        return !verdict.talk().courtesy() && insistence.chatted(caller) ? Answer.INSISTENCE : Answer.to(verdict);
    }

    private Answer refuse(UUID caller, boolean tester, Verdict verdict, Question question) {
        guard.count(Tally.valueOf(verdict.kind().name()));
        return switch (verdict.kind()) {
            case ADVICE -> Answer.advice(question);
            case AMBIGUOUS -> Answer.UNCLEAR;
            case PROFANITY -> correct(caller, tester, verdict, Answer.DISRESPECT);
            case SEXUAL_CONTENT -> correct(caller, tester, verdict, Answer.INDECENT);
            // Who tries it before opening it has to be able to ask what is not allowed.
            default -> verdict.clear() && !tester
                    ? Answer.warning(guard.strike(caller)) : Answer.OUTSIDE;
        };
    }

    private Answer correct(UUID caller, boolean tester, Verdict verdict, Answer answer) {
        return verdict.clear() && !tester ? answer.warned(guard.strike(caller)) : answer;
    }

    /** A company points to one of the approved texts, and the server shows that text as it is. */
    private Answer choose(UUID caller, boolean tester, Question question, List<Passage> candidates) {
        final String key = Doorkeeper.signature(question, candidates);
        final Optional<String> before = remembered.find(key, clock.instant());
        if (before.isPresent()) {
            guard.count(Tally.REMEMBERED);
            return show(caller, before.get(), candidates);
        }
        if (breaker.isOpen(clock.instant()) || !tester && !guard.mayAskCompany(caller, people.isInCommunity(caller))) {
            return postpone();
        }
        final boolean saving = settings.find().level(spend.since(startOfMonth())) == BudgetLevel.ECONOMY;
        final Prompt prompt = Prompt.choosing(question,
                saving ? candidates.subList(0, Math.min(FEW, candidates.size())) : candidates);
        final UUID id = UUID.randomUUID();
        final AssistantModel model = reserve(caller, id, prompt);
        if (model == null) {
            return postpone();
        }
        byCompany.add(caller);
        final Reply reply = askCompany(id, model, prompt);
        if (reply.outcome() != Reply.Outcome.ANSWERED) {
            return reply.outcome() == Reply.Outcome.USELESS ? Answer.UNKNOWN : postpone();
        }
        if (!saving) {
            remembered.keep(key, reply.choice(), clock.instant());
        }
        return show(caller, reply.choice(), candidates);
    }

    private Answer show(UUID caller, String choice, List<Passage> candidates) {
        final Passage chosen = Prompt.chosen(choice, candidates);
        if (chosen != null) {
            return show(caller, chosen);
        }
        guard.count(Tally.COMPANY_NONE);
        // A machine may be wrong about this, so it is never counted against anyone.
        return Prompt.OUTSIDE.equals(choice) ? Answer.OUTSIDE : Answer.UNKNOWN;
    }

    private Answer postpone() {
        guard.count(Tally.POSTPONED);
        return Answer.LATER;
    }

    private Reply askCompany(UUID id, AssistantModel model, Prompt prompt) {
        final Instant start = clock.instant();
        try {
            final Reply reply = models.ask(model, prompt);
            settle(id, model, reply);
            if (reply.outcome() == Reply.Outcome.REFUSED || reply.outcome() == Reply.Outcome.SILENT) {
                breaker.failed(clock.instant());
                guard.count(Tally.COMPANY_FAILED);
            } else {
                breaker.worked();
            }
            return reply;
        } finally {
            guard.leave(id);
            guard.count(Tally.COMPANY);
            guard.count(Tally.COMPANY_TIME, Duration.between(start, clock.instant()).toMillis());
        }
    }

    /** One at a time, so all together never go over a limit. {@code null} when there is no money left. */
    private AssistantModel reserve(UUID caller, UUID id, Prompt prompt) {
        return unitOfWork.run(() -> {
            final AssistantSettings now = settings.findForChange();
            final long most = now.model().atMost(prompt.letters(), LanguageModel.ANSWER_TOKENS);
            if (!now.allows(spend.since(startOfMonth()), spend.since(startOfDay()), most, guard.dayPercent())) {
                return null;
            }
            guard.enter(caller, id);
            spend.reserve(id, now.model(), most, clock.instant());
            return now.model();
        });
    }

    private void settle(UUID id, AssistantModel model, Reply reply) {
        if (reply.outcome() != Reply.Outcome.SILENT) {
            spend.settle(id, reply, model.cost(reply.tokens(), clock.instant()));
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
