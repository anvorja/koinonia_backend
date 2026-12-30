package com.koinonia.people.api;

import com.koinonia.access.Identity;
import com.koinonia.access.RoleHolders;
import com.koinonia.people.api.DeclarationController.DeclarationResponse;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.usecase.GiveAccessUseCase;
import com.koinonia.people.usecase.KeepRecordsUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Official records, only for the office. */
@RestController
@RequestMapping("/api/v1/admin")
class RecordAdminController {
    private static final int MAX_ACCESSES = 50;

    private final KeepRecordsUseCase keepRecords;
    private final GiveAccessUseCase giveAccess;
    private final RoleHolders roles;

    RecordAdminController(KeepRecordsUseCase keepRecords, GiveAccessUseCase giveAccess, RoleHolders roles) {
        this.keepRecords = keepRecords;
        this.giveAccess = giveAccess;
        this.roles = roles;
    }

    @GetMapping("/accounts/{accountId}/record")
    PersonFileResponse view(Principal principal, @PathVariable UUID accountId) {
        return PersonFileResponse.of(keepRecords.view(principal.getName(), accountId));
    }

    @PutMapping("/accounts/{accountId}/record")
    ResponseEntity<Void> save(Principal principal, @PathVariable UUID accountId, @RequestBody RecordBody body) {
        keepRecords.save(principal.getName(), accountId, body.facts(), body.version(), body.note());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/records")
    FoundResponse search(Principal principal, @RequestParam(defaultValue = "") String name,
                         @RequestParam(defaultValue = "0") int page) {
        final KeepRecordsUseCase.Found found = keepRecords.search(principal.getName(), name, page);
        final Map<UUID, List<String>> held = roles.rolesOf(principal.getName(), found.page().stream()
                .map(OfficialRecord::accountId).filter(Objects::nonNull).toList());
        return new FoundResponse(found.total(), KeepRecordsUseCase.PAGE, found.page().stream()
                .map(record -> RecordItem.of(record, held)).toList());
    }

    /** Someone who does not use the application yet. */
    @PostMapping("/records")
    ResponseEntity<CreatedResponse> create(Principal principal, @RequestBody RecordBody body) {
        final UUID id = keepRecords.create(principal.getName(), body.facts(), body.note(), body.anyway());
        return ResponseEntity.created(URI.create("/api/v1/admin/records/" + id)).body(new CreatedResponse(id));
    }

    @GetMapping("/records/{recordId}")
    PersonFileResponse viewRecord(Principal principal, @PathVariable UUID recordId) {
        return PersonFileResponse.of(keepRecords.viewRecord(principal.getName(), recordId));
    }

    @PutMapping("/records/{recordId}")
    ResponseEntity<Void> saveRecord(Principal principal, @PathVariable UUID recordId, @RequestBody RecordBody body) {
        keepRecords.saveRecord(principal.getName(), recordId, body.facts(), body.version(), body.note());
        return ResponseEntity.noContent().build();
    }

    /** Apart from the record, which must open even when the identity provider does not answer. */
    @GetMapping("/records/{recordId}/access")
    AccessResponse access(Principal principal, @PathVariable UUID recordId) {
        return new AccessResponse(giveAccess.hasOwnPassword(principal.getName(), recordId));
    }

    /** The answer carries the temporary passwords, which cannot be read again later. */
    @PostMapping("/record-accesses")
    ResponseEntity<List<GiveAccessUseCase.Given>> giveAccess(Principal principal,
                                                             @Valid @RequestBody AccessBody body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(giveAccess.give(principal.getName(), body.recordIds()));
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

    /**
     * @param version the one that was being edited; 0 to create the record
     * @param anyway  create it even if it looks like someone already registered
     * @param confirmed what the person declared and the office compared; only to answer a declaration
     */
    record RecordBody(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                      LocalDate memberSince, Baptism baptism, LocalDate baptizedOn, String email,
                      String neighborhood, String occupation, String campus, String address, int version,
                      String note, boolean anyway, Set<RecordFacts.Field> confirmed) {
        Set<RecordFacts.Field> checked() {
            return confirmed == null ? Set.of() : confirmed;
        }

        RecordFacts facts() {
            return new RecordFacts(legalName, birthDate, membership, attendingSince, memberSince, baptism,
                    baptizedOn, email, neighborhood, occupation, campus, address);
        }
    }

    record AccessBody(@NotEmpty(message = "Elige al menos una persona.")
                      @Size(max = MAX_ACCESSES, message = "Máximo {max} personas cada vez.") List<UUID> recordIds) {
    }

    /** @param ownPassword the person already chose it, so another temporary one is refused */
    record AccessResponse(boolean ownPassword) {
    }

    record CreatedResponse(UUID id) {
    }

    record FoundResponse(int total, int pageSize, List<RecordItem> items) {
    }

    record RecordItem(UUID id, String legalName, Membership membership, String campus, String sourceCode,
                      boolean hasAccount, List<String> roles) {
        static RecordItem of(OfficialRecord record, Map<UUID, List<String>> held) {
            return new RecordItem(record.id(), record.facts().legalName(), record.facts().membership(),
                    record.facts().campus(), record.sourceCode(), record.accountId() != null,
                    record.accountId() == null ? List.of() : held.getOrDefault(record.accountId(), List.of()));
        }
    }

    record AnswerBody(@NotNull(message = "Indica si la aceptas.") Boolean accepted, String answer) {
    }

    /**
     * @param recordId null while the church keeps nothing about this account
     * @param code     null while the person has no account
     * @param self     someone else must change the record of the caller
     * @param declared what the person sent to be recognized, while nobody has answered it
     */
    record PersonFileResponse(UUID recordId, String displayName, String code, String sourceCode, boolean self,
                              ContactResponse contact, DeclarationResponse declared,
                              RecordResponse official, List<ChangeResponse> history) {
        static PersonFileResponse of(KeepRecordsUseCase.PersonFile file) {
            return new PersonFileResponse(file.official().map(OfficialRecord::id).orElse(null),
                    file.person().map(Identity::displayName).orElse(null),
                    file.person().map(Identity::code).orElse(null),
                    file.official().map(OfficialRecord::sourceCode).orElse(null), file.self(),
                    file.personal().map(data -> new ContactResponse(data.phone(), data.neighborhood(),
                            data.birthDate(), data.address(), file.mayContact())).orElse(null),
                    file.declared().map(DeclarationResponse::of).orElse(null),
                    file.official().map(record -> RecordResponse.of(record, file.today())).orElse(null),
                    file.history().stream().map(change -> new ChangeResponse(RecordResponse.of(change.result(), null),
                            change.note(), change.changedAt())).toList());
        }
    }

    /** Written by the person, so the office must not take it as confirmed. */
    record ContactResponse(String phone, String neighborhood, LocalDate birthDate, String address, boolean mayContact) {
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
