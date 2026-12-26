package com.koinonia.people.api;

import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.usecase.DeclareUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** How the caller asks the church to recognize them. */
@RestController
@RequestMapping("/api/v1/me/declaration")
class DeclarationController {
    private final DeclareUseCase declare;

    DeclarationController(DeclareUseCase declare) {
        this.declare = declare;
    }

    /** Without one the answer has no {@code declaration}, which is not an error. */
    @GetMapping
    OwnDeclarationResponse view(Principal principal) {
        return new OwnDeclarationResponse(declare.view(principal.getName()).map(DeclarationResponse::of)
                .orElse(null));
    }

    @PutMapping
    OwnDeclarationResponse send(Principal principal, @RequestBody DeclarationBody body) {
        return new OwnDeclarationResponse(DeclarationResponse.of(declare.send(principal.getName(), body.facts(),
                body.phone(), body.reference())));
    }

    @DeleteMapping
    ResponseEntity<Void> withdraw(Principal principal) {
        declare.withdraw(principal.getName());
        return ResponseEntity.noContent().build();
    }

    record DeclarationBody(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                           Baptism baptism, String phone, String reference) {
        RecordFacts facts() {
            return new RecordFacts(legalName, birthDate, membership, attendingSince, null, baptism, null, null, null,
                    null, null, null);
        }
    }

    record OwnDeclarationResponse(DeclarationResponse declaration) {
    }

    /** @param answer why it was not accepted; the person can correct it and send it again */
    record DeclarationResponse(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                               Baptism baptism, String phone, String reference, Declaration.Status status,
                               int version, Instant sentAt, String answer) {
        static DeclarationResponse of(Declaration sent) {
            final RecordFacts facts = sent.facts();
            return new DeclarationResponse(facts.legalName(), facts.birthDate(), facts.membership(),
                    facts.attendingSince(), facts.baptism(), sent.phone(), sent.reference(), sent.status(),
                    sent.version(), sent.sentAt(), sent.answer());
        }
    }
}
