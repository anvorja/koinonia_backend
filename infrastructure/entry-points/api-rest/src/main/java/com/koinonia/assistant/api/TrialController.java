package com.koinonia.assistant.api;

import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.TrialTurn;
import com.koinonia.assistant.model.gateways.TrialRepository.Trial;
import com.koinonia.assistant.usecase.ManageAssistantUseCase;
import com.koinonia.assistant.usecase.TryAssistantUseCase;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What the super administrator tried, with its own totals. */
@RestController
@RequestMapping("/api/v1/admin/assistant")
class TrialController {
    private final TryAssistantUseCase trials;
    private final ManageAssistantUseCase manage;

    TrialController(TryAssistantUseCase trials, ManageAssistantUseCase manage) {
        this.trials = trials;
        this.manage = manage;
    }

    @GetMapping("/trials")
    ResponseEntity<List<TrialResponse>> list(Principal principal) {
        return AssistantController.secret(trials.list(principal.getName()).stream().map(TrialResponse::of).toList());
    }

    @GetMapping("/trials/{id}")
    ResponseEntity<DetailResponse> read(Principal principal, @PathVariable UUID id) {
        final TryAssistantUseCase.Detail found = trials.read(principal.getName(), id);
        return AssistantController.secret(new DetailResponse(TrialResponse.of(found.trial()),
                found.turns().stream().map(TurnResponse::of).toList()));
    }

    @PostMapping("/trials/closure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void finish(Principal principal) {
        trials.finish(principal.getName());
    }

    @PutMapping("/trials/turns/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(Principal principal, @PathVariable UUID id, @RequestBody ReviewBody body) {
        trials.review(principal.getName(), id, body.review(), body.note());
    }

    @DeleteMapping("/trials/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void erase(Principal principal, @PathVariable UUID id) {
        trials.erase(principal.getName(), id);
    }

    @PostMapping("/totals/restart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void restartTotals(Principal principal) {
        manage.restartTotals(principal.getName());
    }

    record ReviewBody(TrialTurn.Review review, String note) {
    }

    record TotalResponse(Tally what, long amount) {
    }

    /** @param cost in dollars */
    record TrialResponse(UUID id, Instant startedAt, Instant endedAt, List<TotalResponse> totals, BigDecimal cost,
                         int reviewed, int wrong) {
        static TrialResponse of(Trial trial) {
            return new TrialResponse(trial.id(), trial.startedAt(), trial.endedAt(),
                    trial.totals().entrySet().stream().map(each -> new TotalResponse(each.getKey(), each.getValue()))
                            .toList(), AssistantAdminController.dollars(trial.cost()), trial.reviewed(), trial.wrong());
        }
    }

    record TurnResponse(UUID id, Instant askedAt, String question, Answer.Kind kind, String answer, String source,
                        List<Tally> counted, long companyMillis, AssistantModel model, BigDecimal cost,
                        TrialTurn.Review review, String note) {
        static TurnResponse of(TrialTurn turn) {
            return new TurnResponse(turn.id(), turn.askedAt(), turn.question(), turn.kind(), turn.answer(),
                    turn.source(), turn.counted(), turn.company().toMillis(), turn.model(),
                    AssistantAdminController.dollars(turn.cost()), turn.review(), turn.note());
        }
    }

    record DetailResponse(TrialResponse trial, List<TurnResponse> turns) {
    }
}
