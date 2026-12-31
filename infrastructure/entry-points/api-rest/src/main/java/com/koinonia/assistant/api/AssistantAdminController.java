package com.koinonia.assistant.api;

import com.koinonia.access.Identity;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.BudgetLevel;
import com.koinonia.assistant.model.Request;
import com.koinonia.assistant.model.gateways.SpendRepository;
import com.koinonia.assistant.model.gateways.TallyRepository;
import com.koinonia.assistant.usecase.AskPersonUseCase;
import com.koinonia.assistant.usecase.ManageAssistantUseCase;
import com.koinonia.assistant.usecase.ManageKeysUseCase;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The super administrator decides who answers and sees its cost. The office answers what the assistant could not. */
@RestController
@RequestMapping("/api/v1/admin/assistant")
class AssistantAdminController {
    private static final int UNITS_PER_DOLLAR = 9;

    private final ManageAssistantUseCase manage;
    private final ManageKeysUseCase keys;
    private final AskPersonUseCase person;

    AssistantAdminController(ManageAssistantUseCase manage, ManageKeysUseCase keys, AskPersonUseCase person) {
        this.manage = manage;
        this.keys = keys;
        this.person = person;
    }

    @GetMapping
    ResponseEntity<PanelResponse> panel(Principal principal) {
        final ManageAssistantUseCase.Panel panel = manage.panel(principal.getName());
        return AssistantController.secret(new PanelResponse(panel.settings().open(), panel.settings().model(),
                panel.settings().dollars(), panel.settings().testing(), panel.settings().version(), panel.policyReady(),
                dollars(panel.spent()), dollars(panel.today()), panel.level(),
                panel.options().stream().map(OptionResponse::of).toList(),
                panel.days().stream().map(DayResponse::of).toList(), panel.totals(), panel.countedSince()));
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(Principal principal, @RequestBody SettingsBody body) {
        manage.change(principal.getName(), body.open(), body.model(), body.dollars(), body.testing(),
                body.version());
    }

    @PutMapping("/key")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void putKey(Principal principal, @RequestBody KeyBody body) {
        keys.put(principal.getName(), body.model(), body.key());
    }

    @PostMapping("/key/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeKey(Principal principal, @RequestBody RemovalBody body) {
        keys.remove(principal.getName(), body.model());
    }

    @GetMapping("/balance")
    ResponseEntity<BalanceResponse> balance(Principal principal, @RequestParam(required = false) AssistantModel model) {
        return AssistantController.secret(
                new BalanceResponse(manage.balance(principal.getName(), model).orElse(null)));
    }

    @GetMapping("/requests")
    ResponseEntity<List<RequestResponse>> requests(Principal principal) {
        final AskPersonUseCase.Desk desk = person.desk(principal.getName());
        return AssistantController.secret(desk.requests().stream()
                .map(each -> RequestResponse.of(each, desk.names().get(each.accountId()))).toList());
    }

    @PostMapping("/requests/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        person.answer(principal.getName(), id, body.answer(), body.version());
    }

    static BigDecimal dollars(long units) {
        return BigDecimal.valueOf(units, UNITS_PER_DOLLAR);
    }

    /** @param testing {@code null} when it comes from an application that does not know it */
    record SettingsBody(boolean open, AssistantModel model, int dollars, Boolean testing, int version) {
    }

    record KeyBody(AssistantModel model, String key) {
        /** It never reaches a log. */
        @Override
        public String toString() {
            return "KeyBody[" + model + "]";
        }
    }

    /** @param balance as the company writes it; {@code null} when it never says it */
    record BalanceResponse(String balance) {
    }

    record RemovalBody(AssistantModel model) {
    }

    record AnswerBody(String answer, int version) {
    }

    /**
     * @param spent  in dollars, this month
     * @param today  the part of it that is from today
     * @param totals of each day, without anyone in them
     * @param countedSince when they were last seen from zero; {@code null} if never
     */
    record PanelResponse(boolean open, AssistantModel model, int dollars, boolean testing, int version,
                         boolean policyReady, BigDecimal spent, BigDecimal today, BudgetLevel level,
                         List<OptionResponse> options, List<DayResponse> days,
                         List<TallyRepository.Total> totals, Instant countedSince) {
    }

    record OptionResponse(AssistantModel model, String company, String title, boolean ready, String balance,
                          String keyEnding, Instant keySince) {
        static OptionResponse of(ManageAssistantUseCase.Option option) {
            return new OptionResponse(option.model(), option.model().company(), option.model().title(),
                    option.ready(), option.balance(), option.key() == null ? null : option.key().ending(),
                    option.key() == null ? null : option.key().at());
        }
    }

    record DayResponse(LocalDate day, AssistantModel model, int questions, int useless, long read, long written,
                       BigDecimal cost) {
        static DayResponse of(SpendRepository.Day day) {
            return new DayResponse(day.day(), day.model(), day.questions(), day.useless(), day.read(), day.written(),
                    AssistantAdminController.dollars(day.cost()));
        }
    }

    record RequestResponse(UUID id, String name, String text, String answer, Instant createdAt, int version) {
        static RequestResponse of(Request request, Identity author) {
            return new RequestResponse(request.id(), author == null ? null : author.displayName(), request.text(),
                    request.answer(), request.createdAt(), request.version());
        }
    }
}
