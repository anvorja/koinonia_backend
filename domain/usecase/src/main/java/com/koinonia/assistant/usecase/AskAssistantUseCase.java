package com.koinonia.assistant.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.AssistantSettings;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Question;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.gateways.AssistantSettingsRepository;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.assistant.model.gateways.SpendRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Answers with what the church approved. Neither the question nor the answer is written anywhere. */
public class AskAssistantUseCase {
    static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    private static final String BUSY = "El asistente no pudo responder. Intenta en un momento.";

    private final People people;
    private final Supervision supervision;
    private final Quotas quotas;
    private final Consents consents;
    private final KnowUseCase know;
    private final AssistantSettingsRepository settings;
    private final SpendRepository spend;
    private final LanguageModel models;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AskAssistantUseCase(People people, Supervision supervision, Quotas quotas, Consents consents,
                               KnowUseCase know, AssistantSettingsRepository settings, SpendRepository spend,
                               LanguageModel models, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.supervision = supervision;
        this.quotas = quotas;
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

    public Answer ask(String subject, String text) {
        final Question question = new Question(text);
        // This one does not wait for a consent nor for a company, and leaves the church by no means.
        if (question.speaksOfDanger()) {
            people.caller(subject);
            return Answer.DANGER;
        }
        final Need need = need(subject);
        if (need != null) {
            throw AssistantException.notReady(need.message);
        }
        quotas.askAssistant(subject);
        final Prompt prompt = know.prompt(subject, question);
        final UUID id = UUID.randomUUID();
        final AssistantModel model = reserve(id, prompt);
        final Reply reply = models.ask(model, prompt);
        settle(id, model, reply);
        return switch (reply.outcome()) {
            case ANSWERED -> reply.answer();
            case USELESS -> Answer.UNKNOWN;
            case REFUSED, SILENT -> throw AssistantException.unavailable(BUSY);
        };
    }

    /** One at a time, so all together never go over the limit of the month. */
    private AssistantModel reserve(UUID id, Prompt prompt) {
        return unitOfWork.run(() -> {
            final AssistantSettings now = settings.findForChange();
            final long most = now.model().atMost(prompt.letters(), LanguageModel.ANSWER_TOKENS);
            if (!now.allows(spend.since(startOfMonth()), most)) {
                throw AssistantException.unavailable("El asistente ya respondió todo lo que podía este mes. "
                        + "Vuelve el próximo mes o pregunta a una persona de la iglesia.");
            }
            spend.reserve(id, now.model(), most, clock.instant());
            return now.model();
        });
    }

    private void settle(UUID id, AssistantModel model, Reply reply) {
        if (reply.outcome() != Reply.Outcome.SILENT) {
            spend.settle(id, reply, model.cost(reply.tokens(), clock.instant()));
        }
    }

    Instant startOfMonth() {
        return ZonedDateTime.ofInstant(clock.instant(), CHURCH).withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS)
                .toInstant();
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
