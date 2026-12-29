package com.koinonia.sharing.api;

import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.usecase.AttendSharingUseCase;
import com.koinonia.sharing.usecase.MediateLoansUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The pastors and the secretary. Only the pastors read what went wrong in a loan. */
@RestController
@RequestMapping("/api/v1/admin")
class SharingAdminController {
    private final AttendSharingUseCase attend;
    private final MediateLoansUseCase mediate;

    SharingAdminController(AttendSharingUseCase attend, MediateLoansUseCase mediate) {
        this.attend = attend;
        this.mediate = mediate;
    }

    @GetMapping("/sharing")
    ResponseEntity<DeskResponse> desk(Principal principal) {
        final AttendSharingUseCase.Desk desk = attend.desk(principal.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new DeskResponse(
                desk.gifts().stream().map(OfferedGift::of).toList(), desk.needs().stream().map(AskedNeed::of).toList(),
                desk.things().stream().map(OfferedThing::of).toList(),
                mediate.cases(principal.getName()).stream().map(ProblemCase::of).toList(), desk.medicinesChecked()));
    }

    @GetMapping("/sharing/waiting")
    ResponseEntity<WaitingResponse> waiting(Principal principal) {
        final String subject = principal.getName();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new WaitingResponse(attend.waiting(subject) + mediate.cases(subject).size()));
    }

    @PostMapping("/gifts/{id}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publishGift(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        attend.publish(principal.getName(), id, body.version());
    }

    @PostMapping("/gifts/{id}/return")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void refuseGift(Principal principal, @PathVariable UUID id, @RequestBody ReasonBody body) {
        attend.refuse(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/gifts/{id}/arrival")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void arrived(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        attend.arrived(principal.getName(), id, body.version());
    }

    @PostMapping("/things/{id}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publishThing(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        attend.publishThing(principal.getName(), id, body.version());
    }

    @PostMapping("/things/{id}/return")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void refuseThing(Principal principal, @PathVariable UUID id, @RequestBody ReasonBody body) {
        attend.refuseThing(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/needs/{id}/gift")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assign(Principal principal, @PathVariable UUID id, @RequestBody AssignmentBody body) {
        attend.assign(principal.getName(), id, body.giftId(), body.version());
    }

    @PostMapping("/needs/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void release(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        attend.release(principal.getName(), id, body.version());
    }

    @PostMapping("/needs/{id}/handover")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hand(Principal principal, @PathVariable UUID id, @RequestBody HandoverBody body) {
        attend.hand(principal.getName(), id, body.prescriptionSeen(), body.version());
    }

    @PostMapping("/needs/{id}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(Principal principal, @PathVariable UUID id, @RequestBody ReasonBody body) {
        attend.decline(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/loan-problems/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(Principal principal, @PathVariable UUID id, @RequestBody ReviewBody body) {
        mediate.review(principal.getName(), id, body.outcome(), body.ended());
    }

    record VersionBody(int version) {
    }

    record WaitingResponse(int count) {
    }

    record ReasonBody(String reason, int version) {
        @Override
        public String toString() {
            return "ReasonBody[hidden]";
        }
    }

    record AssignmentBody(UUID giftId, int version) {
    }

    /** @param prescriptionSeen the person showed a valid one */
    record HandoverBody(boolean prescriptionSeen, int version) {
    }

    /** @param ended the loan ends here, even if the thing did not come back */
    record ReviewBody(String outcome, boolean ended) {
        @Override
        public String toString() {
            return "ReviewBody[hidden]";
        }
    }

    /** @param medicinesChecked a pastor cleared someone of the health field to check medicines */
    record DeskResponse(List<OfferedGift> gifts, List<AskedNeed> needs, List<OfferedThing> things,
                        List<ProblemCase> problems, boolean medicinesChecked) {
    }

    /**
     * @param giver     {@code null} without a name
     * @param mine      someone else has to attend it
     * @param expiresOn {@code null} when it is not a medicine
     */
    record OfferedGift(UUID id, String title, String details, String giver, boolean mine, Gift.Status status,
                       boolean atChurch, LocalDate expiresOn, boolean prescription, boolean checked,
                       Instant createdAt, int version) {
        static OfferedGift of(AttendSharingUseCase.Offered given) {
            final Gift gift = given.gift();
            final Gift.Medicine medicine = gift.medicine();
            return new OfferedGift(gift.id(), gift.title(), gift.details(), given.giver(), given.mine(),
                    gift.status(), gift.atChurch(), medicine == null ? null : medicine.expiresOn(),
                    medicine != null && medicine.prescription(), medicine != null && medicine.checkedBy() != null,
                    gift.createdAt(), gift.version());
        }
    }

    /**
     * @param giftId what they chose or receive; {@code null} without one
     * @param ready    they may come for it
     * @param prepared it is set apart in the inventory, and it is handed over from there
     */
    record AskedNeed(UUID id, String person, boolean mine, String what, boolean medicine, Need.Status status,
                     UUID giftId, String gift, boolean ready, boolean prepared, boolean prescription,
                     Instant createdAt, int version) {
        static AskedNeed of(AttendSharingUseCase.Asked given) {
            final Need need = given.need();
            final Gift gift = given.gift();
            final Delivery delivery = given.delivery();
            return new AskedNeed(need.id(), given.person(), given.mine(), need.what(), need.medicine(),
                    need.status(), gift == null ? null : gift.id(),
                    delivery != null ? delivery.describe() : gift == null ? null : gift.title(),
                    gift != null && need.status() == Need.Status.ASSIGNED && gift.isReady(),
                    delivery != null, gift != null && gift.isMedicine() && gift.medicine().prescription()
                    || delivery != null && delivery.needsPrescription(), need.createdAt(),
                    need.version());
        }

        @Override
        public String toString() {
            return "AskedNeed[hidden]";
        }
    }

    record OfferedThing(UUID id, String title, String details, String conditions, String owner, boolean mine,
                        Instant createdAt, int version) {
        static OfferedThing of(AttendSharingUseCase.Lent given) {
            return new OfferedThing(given.thing().id(), given.thing().title(), given.thing().details(),
                    given.thing().conditions(), given.owner(), given.mine(), given.thing().createdAt(),
                    given.thing().version());
        }
    }

    /** @param out the thing is not with its owner */
    record ProblemCase(UUID id, String title, String owner, String borrower, boolean fromOwner, String text,
                       boolean out, Instant createdAt) {
        static ProblemCase of(MediateLoansUseCase.Case given) {
            return new ProblemCase(given.problem().id(), given.title(), given.owner(), given.borrower(),
                    given.isFromOwner(), given.problem().text(), given.isOut(), given.problem().createdAt());
        }

        @Override
        public String toString() {
            return "ProblemCase[hidden]";
        }
    }
}
