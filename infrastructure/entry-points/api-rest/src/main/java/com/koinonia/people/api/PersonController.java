package com.koinonia.people.api;

import com.koinonia.people.model.CommunityProfile;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.usecase.ManageOwnDataUseCase;
import com.koinonia.people.usecase.ViewCommunityProfileUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import org.springframework.web.bind.annotation.RestController;

/** What the church keeps about the caller, and what the community sees of each person. */
@RestController
@RequestMapping("/api/v1")
class PersonController {
    private final ManageOwnDataUseCase manageOwnData;
    private final ViewCommunityProfileUseCase viewProfile;

    PersonController(ManageOwnDataUseCase manageOwnData, ViewCommunityProfileUseCase viewProfile) {
        this.manageOwnData = manageOwnData;
        this.viewProfile = viewProfile;
    }

    @GetMapping("/me/data")
    OwnDataResponse view(Principal principal) {
        return OwnDataResponse.of(manageOwnData.view(principal.getName()));
    }

    @PutMapping("/me/data")
    OwnDataResponse save(Principal principal, @RequestBody PersonalDataBody body) {
        manageOwnData.save(principal.getName(), body.phone(), body.neighborhood(), body.about(), body.birthDate(),
                body.address());
        return view(principal);
    }

    @PutMapping("/me/record")
    OwnDataResponse updateRecord(Principal principal, @RequestBody OwnRecordBody body) {
        manageOwnData.updateRecord(principal.getName(), body.neighborhood(), body.occupation(), body.version());
        return view(principal);
    }

    @PostMapping("/me/data-requests")
    ResponseEntity<RequestResponse> ask(Principal principal, @Valid @RequestBody AskRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(RequestResponse.of(
                manageOwnData.ask(principal.getName(), body.kind(), body.message())));
    }

    @GetMapping("/community/people/{accountId}")
    CommunityProfile find(Principal principal, @PathVariable UUID accountId) {
        return viewProfile.find(principal.getName(), accountId);
    }

    record PersonalDataBody(String phone, String neighborhood, String about, LocalDate birthDate, String address) {
        static PersonalDataBody of(PersonalData data) {
            return new PersonalDataBody(data.phone(), data.neighborhood(), data.about(), data.birthDate(),
                    data.address());
        }
    }

    /** @param version the one that the person was looking at */
    record OwnRecordBody(String neighborhood, String occupation, int version) {
    }

    record AskRequest(@NotNull(message = "Elige qué necesitas.") DataRequest.Kind kind, String message) {
    }

    /** @param community what others see, or would see if {@code visibility} allowed it */
    record OwnDataResponse(PersonalDataBody personal, RecordResponse official, List<RequestResponse> requests,
                           CommunityProfile.Visibility visibility, CommunityProfile community) {
        static OwnDataResponse of(ManageOwnDataUseCase.OwnData data) {
            return new OwnDataResponse(data.personal().map(PersonalDataBody::of).orElse(null),
                    data.official().map(record -> RecordResponse.of(record, data.today())).orElse(null),
                    data.requests().stream().map(RequestResponse::of).toList(), data.community().visibility(),
                    data.community().profile());
        }
    }

    record RequestResponse(UUID id, DataRequest.Kind kind, String message, Instant createdAt,
                           DataRequest.Status status, String answer) {
        static RequestResponse of(DataRequest request) {
            return new RequestResponse(request.id(), request.kind(), request.message(), request.createdAt(),
                    request.status(), request.answer());
        }
    }
}
