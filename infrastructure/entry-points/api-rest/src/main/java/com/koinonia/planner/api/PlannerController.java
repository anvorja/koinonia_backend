package com.koinonia.planner.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.koinonia.groups.HomePlanning;
import com.koinonia.groups.Rhythm;
import com.koinonia.planner.model.PlannerSettings;
import com.koinonia.planner.usecase.AdjustPlannerUseCase;
import com.koinonia.planner.usecase.CallForHomesUseCase;
import com.koinonia.planner.usecase.PlanGroupsUseCase;
import com.koinonia.shared.Headcount;
import java.security.Principal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Where new groups could meet. It never says who waits nor where anyone lives. */
@RestController
@RequestMapping("/api/v1")
class PlannerController {
    private final PlanGroupsUseCase planGroups;
    private final CallForHomesUseCase callForHomes;
    private final AdjustPlannerUseCase adjustPlanner;

    PlannerController(PlanGroupsUseCase planGroups, CallForHomesUseCase callForHomes,
                      AdjustPlannerUseCase adjustPlanner) {
        this.planGroups = planGroups;
        this.callForHomes = callForHomes;
        this.adjustPlanner = adjustPlanner;
    }

    /** Nothing is kept: it is only a question with several parts. */
    @PostMapping("/admin/group-plans")
    PlanResponse plan(Principal principal, @RequestBody PlanBody body) {
        return PlanResponse.of(planGroups.plan(principal.getName(), body.goal(), body.slot()));
    }

    @PostMapping("/admin/group-plans/homes/{offerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void prepare(Principal principal, @PathVariable UUID offerId, @RequestBody PrepareBody body) {
        planGroups.prepare(principal.getName(), offerId, body.slot(), body.name(), body.leaderCode());
    }

    @PostMapping("/admin/group-plans/groups/{id}/notice")
    ToldResponse tell(Principal principal, @PathVariable UUID id) {
        return new ToldResponse(planGroups.tell(principal.getName(), id).number());
    }

    @GetMapping("/admin/home-calls")
    List<CallResponse> calls(Principal principal) {
        return callForHomes.open(principal.getName()).stream()
                .map(each -> new CallResponse(each.id(), each.area(), each.lastDay())).toList();
    }

    @PostMapping("/admin/home-calls")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void call(Principal principal, @RequestBody CallBody body) {
        callForHomes.call(principal.getName(), body.area());
    }

    @DeleteMapping("/admin/home-calls/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id) {
        callForHomes.close(principal.getName(), id);
    }

    @GetMapping("/community/home-calls")
    List<String> read(Principal principal) {
        return callForHomes.read(principal.getName());
    }

    @GetMapping("/admin/group-plans/settings")
    PlannerSettings settings(Principal principal) {
        return adjustPlanner.read(principal.getName());
    }

    @PutMapping("/admin/group-plans/settings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void adjust(Principal principal, @RequestBody PlannerSettings body) {
        adjustPlanner.adjust(principal.getName(), body);
    }

    record PlanBody(PlanGroupsUseCase.Goal goal, DayOfWeek day, @JsonFormat(pattern = "HH:mm") LocalTime time,
                    Rhythm rhythm) {
        HomePlanning.Slot slot() {
            return new HomePlanning.Slot(day, time, rhythm);
        }
    }

    record PrepareBody(DayOfWeek day, @JsonFormat(pattern = "HH:mm") LocalTime time, Rhythm rhythm, String name,
                       String leaderCode) {
        HomePlanning.Slot slot() {
            return new HomePlanning.Slot(day, time, rhythm);
        }
    }

    record CallBody(String area) {
    }

    record CallResponse(UUID id, String area, LocalDate lastDay) {
    }

    /** @param people {@code null} when they are few */
    record ToldResponse(Integer people) {
    }

    /** Each number of people is {@code null} when it is small. */
    record PlanResponse(boolean decides, int minimum, Integer waiting, Integer unplaced, int offered, int fit,
                        List<HomePlanning.Fit> others, List<OptionResponse> options,
                        List<PlanGroupsUseCase.Zone> zones, Integer scattered) {
        static PlanResponse of(PlanGroupsUseCase.Result result) {
            return new PlanResponse(result.decides(), Headcount.SHOWN_FROM, result.waiting().number(),
                    result.unplaced().number(), result.offered(), result.fit(), result.others(),
                    result.options().stream().map(OptionResponse::of).toList(), result.zones(),
                    result.scattered().number());
        }
    }

    record OptionResponse(String title, Integer seated, Integer pending, int average,
                          List<PlanGroupsUseCase.Chosen> homes, List<JoinedResponse> groups) {
        static OptionResponse of(PlanGroupsUseCase.Option option) {
            return new OptionResponse(option.title(), option.seated().number(), option.pending().number(),
                    option.average(), option.homes(), option.groups().stream()
                            .map(each -> new JoinedResponse(each.id(), each.name(), each.people().number())).toList());
        }
    }

    record JoinedResponse(UUID id, String name, Integer people) {
    }
}
