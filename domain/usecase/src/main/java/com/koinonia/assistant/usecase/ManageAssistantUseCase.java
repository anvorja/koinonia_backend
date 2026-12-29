package com.koinonia.assistant.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.AssistantSettings;
import com.koinonia.assistant.model.gateways.AssistantSettingsRepository;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.assistant.model.gateways.SpendRepository;
import com.koinonia.privacy.PolicyText;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Who answers, how much it may cost and how much it has cost. Only for the super administrator. */
public class ManageAssistantUseCase {
    private static final Duration SHOWN = Duration.ofDays(180);
    /** Title of the part of the policy that says that the questions go to a company. */
    private static final String POLICY_PART = "\nAsistente\n";

    private final Supervision supervision;
    private final People people;
    private final AskAssistantUseCase asking;
    private final AssistantSettingsRepository settings;
    private final SpendRepository spend;
    private final LanguageModel models;
    private final PolicyText policy;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageAssistantUseCase(Supervision supervision, People people, AskAssistantUseCase asking,
                                  AssistantSettingsRepository settings, SpendRepository spend, LanguageModel models,
                                  PolicyText policy, UnitOfWork unitOfWork, Clock clock) {
        this.supervision = supervision;
        this.people = people;
        this.asking = asking;
        this.settings = settings;
        this.spend = spend;
        this.models = models;
        this.policy = policy;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Panel panel(String subject) {
        supervision.check(subject);
        final Instant now = clock.instant();
        return new Panel(settings.find(), policyReady(), spend.since(asking.startOfMonth()),
                Arrays.stream(AssistantModel.values())
                        .map(each -> new Option(each, models.isReady(each), models.balance(each).orElse(null)))
                        .toList(),
                spend.daily(now.minus(SHOWN)));
    }

    public void change(String subject, boolean open, AssistantModel model, int dollars, int version) {
        supervision.check(subject);
        final UUID by = people.caller(subject).id();
        if (model == null) {
            throw AssistantException.invalid("Elige un modelo.");
        }
        if (open && !models.isReady(model)) {
            throw AssistantException.notReady("Falta la clave de " + model.company() + " en el servidor.");
        }
        if (open && !policyReady()) {
            throw AssistantException.notReady("Antes de abrirlo, la política de datos debe explicar el asistente.");
        }
        unitOfWork.run(() -> {
            final AssistantSettings next = settings.findForChange().change(open, model, dollars, version);
            settings.save(next, by, clock.instant());
            return next;
        });
    }

    private boolean policyReady() {
        return policy.inForce().filter(text -> text.contains(POLICY_PART)).isPresent();
    }

    /** @param balance as the company writes it; {@code null} when it does not say */
    public record Option(AssistantModel model, boolean ready, String balance) {
    }

    /** @param spent this month, with the questions that are being answered */
    public record Panel(AssistantSettings settings, boolean policyReady, long spent, List<Option> options,
                        List<SpendRepository.Day> days) {
    }
}
