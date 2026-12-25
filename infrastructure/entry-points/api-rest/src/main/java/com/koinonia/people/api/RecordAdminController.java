package com.koinonia.people.api;

import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.usecase.KeepRecordsUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Official records, only for the office. */
@RestController
@RequestMapping("/api/v1/admin")
class RecordAdminController {
    private final KeepRecordsUseCase keepRecords;

    RecordAdminController(KeepRecordsUseCase keepRecords) {
        this.keepRecords = keepRecords;
    }

    @GetMapping("/accounts/{accountId}/record")
    PersonFileResponse view(Principal principal, @PathVariable UUID accountId) {
        return PersonFileResponse.of(keepRecords.view(principal.getName(), accountId));
    }

    @PutMapping("/accounts/{accountId}/record")
    ResponseEntity<Void> save(Principal principal, @PathVariable UUID accountId, @RequestBody RecordBody body) {
        keepRecords.save(principal.getName(), new OfficialRecord(null, accountId, body.legalName(),
                body.birthDate(), body.membership(), body.attendingSince(), body.memberSince(), body.baptizedOn(),
                body.version()), body.note());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/data-requests")
    List<OpenRequestResponse> openRequests(Principal principal) {
        return keepRecords.openRequests(principal.getName()).stream().map(OpenRequestResponse::of).toList();
    }

    @PostMapping("/data-requests/{id}/answer")
    ResponseEntity<Void> resolve(Principal principal, @PathVariable UUID id, @Valid @RequestBody AnswerBody body) {
        keepRecords.resolve(principal.getName(), id, body.accepted(), body.answer());
        return ResponseEntity.noContent().build();
    }

    /** @param version the one that was being edited; 0 to create the record */
    record RecordBody(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                      LocalDate memberSince, LocalDate baptizedOn, int version, String note) {
    }

    record AnswerBody(@NotNull(message = "Indica si la aceptas.") Boolean accepted, String answer) {
    }

    /** @param self someone else must change the record of the caller */
    record PersonFileResponse(String displayName, String code, boolean self, ContactResponse contact,
                              RecordResponse official, List<ChangeResponse> history) {
        static PersonFileResponse of(KeepRecordsUseCase.PersonFile file) {
            return new PersonFileResponse(file.person().displayName(), file.person().code(), file.self(),
                    file.personal().map(data -> new ContactResponse(data.phone(), data.neighborhood(),
                            data.birthDate(), file.mayContact())).orElse(null),
                    file.official().map(RecordResponse::of).orElse(null),
                    file.history().stream().map(change -> new ChangeResponse(RecordResponse.of(change.result()),
                            change.note(), change.changedAt())).toList());
        }
    }

    /** Written by the person, so the office must not take it as confirmed. */
    record ContactResponse(String phone, String neighborhood, LocalDate birthDate, boolean mayContact) {
    }

    record ChangeResponse(RecordResponse result, String note, Instant changedAt) {
    }

    record OpenRequestResponse(UUID id, UUID accountId, String displayName, String code, DataRequest.Kind kind,
                               String message, Instant createdAt) {
        static OpenRequestResponse of(KeepRecordsUseCase.OpenRequest open) {
            final DataRequest request = open.request();
            return new OpenRequestResponse(request.id(), request.accountId(), open.author().displayName(),
                    open.author().code(), request.kind(), request.message(), request.createdAt());
        }
    }
}
