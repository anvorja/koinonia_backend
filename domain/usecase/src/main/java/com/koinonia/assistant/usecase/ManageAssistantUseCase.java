package com.koinonia.assistant.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.assistant.model.AssistantException;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.AssistantSettings;
import com.koinonia.assistant.model.BudgetLevel;
import com.koinonia.assistant.model.gateways.AssistantSettingsRepository;
import com.koinonia.assistant.model.gateways.KeyChangeRepository;
import com.koinonia.assistant.model.gateways.KeyChangeRepository.KeyChange;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.assistant.model.gateways.SpendRepository;
import com.koinonia.assistant.model.gateways.TallyRepository;
import com.koinonia.privacy.PolicyText;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Who answers, how much it may cost and how much it has cost. Only for the super administrator. */
public class ManageAssistantUseCase {
    private static final Duration SHOWN = Duration.ofDays(180);
    private static final int COUNTED_DAYS = 30;

    private final Supervision supervision;
    private final People people;
    private final AskAssistantUseCase asking;
    private final GuardAssistantUseCase guard;
    private final AssistantSettingsRepository settings;
    private final SpendRepository spend;
    private final KeyChangeRepository keys;
    private final LanguageModel models;
    private final PolicyText policy;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageAssistantUseCase(Supervision supervision, People people, AskAssistantUseCase asking,
                                  GuardAssistantUseCase guard, AssistantSettingsRepository settings,
                                  SpendRepository spend,
                                  KeyChangeRepository keys, LanguageModel models, PolicyText policy,
                                  UnitOfWork unitOfWork, Clock clock) {
        this.supervision = supervision;
        this.people = people;
        this.asking = asking;
        this.guard = guard;
        this.settings = settings;
        this.spend = spend;
        this.keys = keys;
        this.models = models;
        this.policy = policy;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Panel panel(String subject) {
        supervision.check(subject);
        final Instant now = clock.instant();
        final Map<AssistantModel, KeyChange> changes = keys.latest();
        final AssistantSettings chosen = settings.find();
        final long month = spend.since(asking.startOfMonth());
        return new Panel(chosen, policyReady(), month, spend.since(asking.startOfDay()), chosen.level(month),
                Arrays.stream(AssistantModel.values())
                        .map(each -> option(each, changes.get(each))).toList(),
                spend.daily(now.minus(SHOWN)), guard.totals(COUNTED_DAYS), guard.restartedAt());
    }

    private Option option(AssistantModel model, KeyChange change) {
        final boolean ready = models.isReady(model);
        return new Option(model, ready, models.balance(model).orElse(null), ready ? change : null);
    }

    /** Asked at this moment, for any company with a key, also when another one answers. Empty when it never says it. */
    public Optional<String> balance(String subject, AssistantModel model) {
        supervision.check(subject);
        if (model == null) {
            throw AssistantException.invalid("Elige una empresa.");
        }
        if (!models.isReady(model)) {
            throw AssistantException.notReady("Falta la clave de " + model.company() + ".");
        }
        final Optional<String> balance = models.balance(model);
        if (balance.isEmpty() && model.tellsBalance()) {
            throw AssistantException.unavailable(model.company() + " no respondió. Intenta de nuevo en unos minutos.");
        }
        return balance;
    }

    public void change(String subject, boolean open, AssistantModel model, int dollars, Boolean testing,
                       int version) {
        supervision.check(subject);
        final UUID by = people.caller(subject).id();
        if (model == null) {
            throw AssistantException.invalid("Elige un modelo.");
        }
        if (open && !models.isReady(model)) {
            throw AssistantException.notReady("Falta la clave de " + model.company() + ".");
        }
        if (open && !policyReady()) {
            throw AssistantException.notReady("Antes de abrirlo, la política de datos debe explicar el asistente.");
        }
        unitOfWork.run(() -> {
            final AssistantSettings next = settings.findForChange()
                    .change(open, model, dollars, testing, version);
            settings.save(next, by, clock.instant());
            return next;
        });
    }

    /** To see how people use it from now on, without what was counted while it was tried. */
    public void restartTotals(String subject) {
        supervision.check(subject);
        final UUID by = people.caller(subject).id();
        unitOfWork.run(() -> {
            guard.restart(by);
            return by;
        });
    }

    private boolean policyReady() {
        return policy.inForce().filter(Purpose.ASSISTANT::isExplainedIn).isPresent();
    }

    /**
     * @param balance as the company writes it; {@code null} when it does not say
     * @param key     when it was put and how it ends; {@code null} without a key, or when it came with the server
     */
    public record Option(AssistantModel model, boolean ready, String balance, KeyChange key) {
    }

    /**
     * @param spent  this month, with the questions that are being answered
     * @param today  the part of it that is from today
     * @param totals of the last days, without anyone in them
     * @param countedSince when they were last seen from zero; {@code null} if never
     */
    public record Panel(AssistantSettings settings, boolean policyReady, long spent, long today, BudgetLevel level,
                        List<Option> options, List<SpendRepository.Day> days, List<TallyRepository.Total> totals,
                        Instant countedSince) {
    }
}
