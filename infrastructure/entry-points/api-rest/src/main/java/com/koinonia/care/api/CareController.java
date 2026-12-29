package com.koinonia.care.api;

import com.koinonia.care.model.CareStatus;
import com.koinonia.care.model.Help;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.usecase.AskForCareUseCase;
import com.koinonia.care.usecase.AttendIncidentsUseCase;
import com.koinonia.care.usecase.GoToCareUseCase;
import com.koinonia.people.HomeAddresses.Resident;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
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

/** For who needs help at home, and for who goes. */
@RestController
@RequestMapping("/api/v1/me")
class CareController {
    private final AskForCareUseCase askForCare;
    private final GoToCareUseCase goToCare;
    private final AttendIncidentsUseCase incidents;

    CareController(AskForCareUseCase askForCare, GoToCareUseCase goToCare, AttendIncidentsUseCase incidents) {
        this.askForCare = askForCare;
        this.goToCare = goToCare;
        this.incidents = incidents;
    }

    @GetMapping("/care")
    ResponseEntity<OwnResponse> own(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new OwnResponse(askForCare.own(principal.getName()).map(OwnCase::of).orElse(null)));
    }

    @PutMapping("/care")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @RequestBody AskBody body) {
        askForCare.ask(principal.getName(), body.help());
    }

    @DeleteMapping("/care")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal) {
        askForCare.withdraw(principal.getName());
    }

    @PostMapping("/care/visits/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        askForCare.answer(principal.getName(), id, body.accepted());
    }

    @PostMapping("/care-incidents")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(Principal principal, @RequestBody IncidentBody body) {
        incidents.report(principal.getName(), body.caseId(), body.aboutId(), body.text());
    }

    @GetMapping("/care-visits")
    ResponseEntity<List<AssignedResponse>> assigned(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(goToCare.assigned(principal.getName()).stream().map(AssignedResponse::of).toList());
    }

    @GetMapping("/care-visits/{id}/address")
    ResponseEntity<AddressResponse> address(Principal principal, @PathVariable UUID id) {
        final Resident resident = goToCare.address(principal.getName(), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new AddressResponse(resident.address(), resident.phone()));
    }

    @PostMapping("/care-visits/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void finish(Principal principal, @PathVariable UUID id) {
        goToCare.finish(principal.getName(), id);
    }

    @DeleteMapping("/care-visits/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cannotGo(Principal principal, @PathVariable UUID id) {
        goToCare.cannotGo(principal.getName(), id);
    }

    private static List<PersonResponse> named(Map<UUID, String> names) {
        return names.entrySet().stream().map(each -> new PersonResponse(each.getKey(), each.getValue()))
                .sorted(Comparator.comparing(PersonResponse::name)).toList();
    }

    record AskBody(Set<Help> help) {
    }

    record AnswerBody(boolean accepted) {
    }

    /** @param aboutId {@code null} when it is about nobody of the case */
    record IncidentBody(UUID caseId, UUID aboutId, String text) {
        @Override
        public String toString() {
            return "IncidentBody[hidden]";
        }
    }

    /** @param care {@code null} when there is none open */
    record OwnResponse(OwnCase care) {
    }

    /** @param people whom something may be reported about */
    record OwnCase(UUID id, List<Help> help, CareStatus status, String responsible, VisitResponse visit,
                   List<PersonResponse> people) {
        static OwnCase of(AskForCareUseCase.Own own) {
            return new OwnCase(own.care().id(), own.care().help().stream().sorted().toList(), own.care().status(),
                    own.responsible(), own.visit() == null ? null : VisitResponse.of(own.visit(), own.names()),
                    named(own.names()));
        }
    }

    record VisitResponse(UUID id, LocalDate day, LocalTime at, OutingStatus status, List<String> companions) {
        static VisitResponse of(Outing visit, Map<UUID, String> names) {
            return new VisitResponse(visit.id(), visit.day(), visit.at(), visit.status(),
                    visit.companions().stream().map(each -> names.getOrDefault(each, "Sin nombre")).toList());
        }
    }

    record PersonResponse(UUID id, String name) {
    }

    /** @param showsAddress the address may be asked for today */
    record AssignedResponse(UUID caseId, String name, List<Help> help, String responsible, VisitResponse visit,
                            boolean showsAddress, List<PersonResponse> people) {
        static AssignedResponse of(GoToCareUseCase.Assigned given) {
            return new AssignedResponse(given.care().id(), given.name(),
                    given.care().help().stream().sorted().toList(), given.responsible(),
                    VisitResponse.of(given.visit(), given.names()), given.showsAddress(), named(given.names()));
        }
    }

    /** @param phone {@code null} when the person does not let the church call them */
    record AddressResponse(String address, String phone) {
        @Override
        public String toString() {
            return "AddressResponse[hidden]";
        }
    }
}
