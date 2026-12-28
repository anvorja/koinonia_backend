package com.koinonia.people.api;

import com.koinonia.people.api.DeclarationController.DeclarationResponse;
import com.koinonia.people.api.RecordAdminController.RecordBody;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.usecase.AnswerDeclarationsUseCase;
import com.koinonia.people.usecase.AnswerDeclarationsUseCase.Check;
import com.koinonia.people.usecase.AnswerDeclarationsUseCase.Review;
import com.koinonia.people.usecase.AnswerDeclarationsUseCase.Waiting;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Those who registered by themselves and wait for the office. */
@RestController
@RequestMapping("/api/v1/admin/declarations")
class DeclarationAdminController {
    private final AnswerDeclarationsUseCase answer;

    DeclarationAdminController(AnswerDeclarationsUseCase answer) {
        this.answer = answer;
    }

    @GetMapping
    List<WaitingResponse> open(Principal principal) {
        return answer.open(principal.getName()).stream().map(WaitingResponse::of).toList();
    }

    @GetMapping("/{accountId}")
    ReviewResponse review(Principal principal, @PathVariable UUID accountId) {
        return ReviewResponse.of(answer.review(principal.getName(), accountId));
    }

    @PostMapping("/{accountId}/join")
    ResponseEntity<Void> join(Principal principal, @PathVariable UUID accountId, @Valid @RequestBody JoinBody body) {
        answer.join(principal.getName(), accountId, body.recordId(), body.note(), body.version());
        return ResponseEntity.noContent().build();
    }

    /** The version is the one of the declaration. */
    @PostMapping("/{accountId}/record")
    ResponseEntity<Void> register(Principal principal, @PathVariable UUID accountId, @RequestBody RecordBody body) {
        answer.register(principal.getName(), accountId, body.facts(),
                new Check(body.note(), body.checked(), body.anyway()), body.version());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{accountId}/rejection")
    ResponseEntity<Void> reject(Principal principal, @PathVariable UUID accountId, @RequestBody RejectionBody body) {
        answer.reject(principal.getName(), accountId, body.reason(), body.version());
        return ResponseEntity.noContent().build();
    }

    record JoinBody(@NotNull(message = "Elige una ficha.") UUID recordId, String note, int version) {
    }

    record RejectionBody(String reason, int version) {
    }

    record WaitingResponse(UUID accountId, String legalName, String displayName, String code, Instant sentAt) {
        static WaitingResponse of(Waiting waiting) {
            return new WaitingResponse(waiting.declaration().accountId(), waiting.declaration().facts().legalName(),
                    waiting.author().displayName(), waiting.author().code(), waiting.declaration().sentAt());
        }
    }

    /**
     * @param withdrawn someone of the office took the verification of this account away before
     * @param self      someone else must answer the caller
     */
    record ReviewResponse(DeclarationResponse declaration, String displayName, String code, boolean withdrawn,
                          boolean self, List<SimilarResponse> similar) {
        static ReviewResponse of(Review review) {
            return new ReviewResponse(DeclarationResponse.of(review.declaration()), review.author().displayName(),
                    review.author().code(), review.withdrawn(), review.self(),
                    review.similar().stream()
                            .map(record -> SimilarResponse.of(record, review.declaration().accountId())).toList());
        }
    }

    /** @param taken it belongs to another account, so it cannot be joined to this one */
    record SimilarResponse(UUID id, RecordResponse record, boolean taken) {
        static SimilarResponse of(OfficialRecord record, UUID accountId) {
            return new SimilarResponse(record.id(), RecordResponse.of(record, null),
                    record.accountId() != null && !record.accountId().equals(accountId));
        }
    }
}
