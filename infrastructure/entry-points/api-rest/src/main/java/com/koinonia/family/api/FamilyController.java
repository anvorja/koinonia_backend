package com.koinonia.family.api;

import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.usecase.ManageHomeUseCase;
import com.koinonia.family.usecase.ManageMinorsUseCase;
import com.koinonia.family.usecase.ManageTiesUseCase;
import com.koinonia.family.usecase.MeetFamilyUseCase;
import com.koinonia.family.usecase.ReadFamilyHistoryUseCase;
import java.security.Principal;
import java.time.LocalDate;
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

/** Relatives, home and represented minors of the person who asks. */
@RestController
@RequestMapping("/api/v1/me/family")
class FamilyController {
    private final MeetFamilyUseCase meetFamily;
    private final ManageTiesUseCase manageTies;
    private final ManageHomeUseCase manageHome;
    private final ManageMinorsUseCase manageMinors;
    private final ReadFamilyHistoryUseCase history;

    FamilyController(MeetFamilyUseCase meetFamily, ManageTiesUseCase manageTies, ManageHomeUseCase manageHome,
                     ManageMinorsUseCase manageMinors, ReadFamilyHistoryUseCase history) {
        this.meetFamily = meetFamily;
        this.manageTies = manageTies;
        this.manageHome = manageHome;
        this.manageMinors = manageMinors;
        this.history = history;
    }

    @GetMapping
    FamilyResponse view(Principal principal) {
        final String subject = principal.getName();
        final ManageHomeUseCase.View home = manageHome.view(subject);
        return new FamilyResponse(meetFamily.need(subject).orElse(null), manageTies.list(subject),
                home.home().orElse(null), home.invitations(),
                manageMinors.list(subject).stream().map(MinorResponse::of).toList(), history.list(subject));
    }

    @PostMapping("/relatives")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void propose(Principal principal, @RequestBody RelativeBody body) {
        manageTies.propose(principal.getName(), body.code(), body.kind());
    }

    @PostMapping("/relatives/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answerRelative(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        manageTies.answer(principal.getName(), id, body.accepted());
    }

    @DeleteMapping("/relatives/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void endRelative(Principal principal, @PathVariable UUID id) {
        manageTies.end(principal.getName(), id);
    }

    @PostMapping("/relatives/{id}/correction")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void correct(Principal principal, @PathVariable UUID id, @RequestBody CorrectionBody body) {
        manageTies.correct(principal.getName(), id, body.kind());
    }

    /** Whoever asked for it takes it back by not accepting it. */
    @PostMapping("/relatives/{id}/correction/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answerCorrection(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        manageTies.answerCorrection(principal.getName(), id, body.accepted());
    }

    @DeleteMapping("/history/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deletePast(Principal principal, @PathVariable UUID id) {
        history.delete(principal.getName(), id);
    }

    @PutMapping("/home")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void renameHome(Principal principal, @RequestBody HomeBody body) {
        manageHome.rename(principal.getName(), body.name());
    }

    @PostMapping("/home")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void openHome(Principal principal, @RequestBody HomeBody body) {
        manageHome.open(principal.getName(), body.name());
    }

    @PostMapping("/home/invitations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void invite(Principal principal, @RequestBody InvitationBody body) {
        manageHome.invite(principal.getName(), body.code());
    }

    @PostMapping("/home/invitations/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answerInvitation(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        manageHome.answer(principal.getName(), id, body.accepted());
    }

    @PostMapping("/home/minors")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void bring(Principal principal, @RequestBody BringBody body) {
        manageHome.bring(principal.getName(), body.minorId());
    }

    @DeleteMapping("/home/members/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(Principal principal, @PathVariable UUID id) {
        manageHome.remove(principal.getName(), id);
    }

    @PostMapping("/minors")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void declare(Principal principal, @RequestBody MinorBody body) {
        manageMinors.declare(principal.getName(), body.kind(), body.legalName(), body.birthDate(), body.authorized(),
                body.policyVersion());
    }

    @DeleteMapping("/minors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal, @PathVariable UUID id) {
        manageMinors.withdraw(principal.getName(), id);
    }

    record RelativeBody(String code, TieKind kind) {
    }

    record CorrectionBody(TieKind kind) {
    }

    record AnswerBody(boolean accepted) {
    }

    record HomeBody(String name) {
    }

    record InvitationBody(String code) {
    }

    record BringBody(UUID minorId) {
    }

    record MinorBody(TieKind kind, String legalName, LocalDate birthDate, boolean authorized, int policyVersion) {
        @Override
        public String toString() {
            return "MinorBody[" + kind + "]";
        }
    }

    /**
     * @param needs what this person still has to do before taking part, or {@code null}
     * @param past  what ended in the last year
     */
    record FamilyResponse(MeetFamilyUseCase.Need needs, List<ManageTiesUseCase.Relative> relatives,
                          ManageHomeUseCase.Lived home, List<ManageHomeUseCase.Invitation> invitations,
                          List<MinorResponse> minors, List<ReadFamilyHistoryUseCase.Past> past) {
    }

    record MinorResponse(UUID id, TieKind kind, MinorStatus status, String legalName, LocalDate birthDate,
                         LocalDate attendingSince, LocalDate baptizedOn, String answer) {
        static MinorResponse of(ManageMinorsUseCase.Represented each) {
            final Minor minor = each.minor();
            return each.record().map(record -> new MinorResponse(minor.id(), minor.kind(), minor.status(),
                            record.legalName(), record.birthDate(), record.attendingSince(), record.baptizedOn(), null))
                    .orElseGet(() -> new MinorResponse(minor.id(), minor.kind(), minor.status(), minor.legalName(),
                            minor.birthDate(), null, null, minor.answer()));
        }
    }
}
