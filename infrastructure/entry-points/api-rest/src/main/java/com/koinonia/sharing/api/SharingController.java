package com.koinonia.sharing.api;

import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.Problem;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.usecase.CheckMedicinesUseCase;
import com.koinonia.sharing.usecase.GiveUseCase;
import com.koinonia.sharing.usecase.KeepSharingUseCase.Requirement;
import com.koinonia.sharing.usecase.LendUseCase;
import com.koinonia.sharing.usecase.MediateLoansUseCase;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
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

/** For who gives, needs, lends or borrows, and for who checks the medicines. */
@RestController
@RequestMapping("/api/v1")
class SharingController {
    private final GiveUseCase give;
    private final LendUseCase lend;
    private final MediateLoansUseCase mediate;
    private final CheckMedicinesUseCase medicines;

    SharingController(GiveUseCase give, LendUseCase lend, MediateLoansUseCase mediate,
                      CheckMedicinesUseCase medicines) {
        this.give = give;
        this.lend = lend;
        this.mediate = mediate;
        this.medicines = medicines;
    }

    @GetMapping("/community/sharing")
    ResponseEntity<CatalogueResponse> available(Principal principal) {
        final String subject = principal.getName();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new CatalogueResponse(
                give.available(subject).stream()
                        .map(each -> new AvailableGift(each.id(), each.title(), each.details())).toList(),
                lend.available(subject).stream().map(AvailableThing::of).toList()));
    }

    @GetMapping("/me/sharing")
    ResponseEntity<OwnResponse> own(Principal principal) {
        final GiveUseCase.Own given = give.own(principal.getName());
        final LendUseCase.Own lent = lend.own(principal.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new OwnResponse(given.requirement(),
                given.gifts().stream().map(OwnGift::of).toList(), given.needs().stream().map(OwnNeed::of).toList(),
                lent.things().stream().map(OwnThing::of).toList(), lent.lent().stream().map(LoanResponse::of).toList(),
                lent.borrowed().stream().map(LoanResponse::of).toList()));
    }

    @PostMapping("/me/gifts")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offerGift(Principal principal, @RequestBody GiftBody body) {
        final MedicineBody medicine = body.medicine();
        give.offer(principal.getName(), body.title(), body.details(), medicine == null ? null
                : GiveUseCase.medicine(medicine.expiresOn(), medicine.prescription(), medicine.fit()));
    }

    @DeleteMapping("/me/gifts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdrawGift(Principal principal, @PathVariable UUID id) {
        give.withdraw(principal.getName(), id);
    }

    @PostMapping("/me/needs")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void askFor(Principal principal, @RequestBody NeedBody body) {
        give.ask(principal.getName(), body.giftId(), body.what(), body.medicine());
    }

    @DeleteMapping("/me/needs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stopAsking(Principal principal, @PathVariable UUID id) {
        give.stopAsking(principal.getName(), id);
    }

    @PostMapping("/me/needs/{id}/confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void received(Principal principal, @PathVariable UUID id) {
        give.confirm(principal.getName(), id);
    }

    @PostMapping("/me/things")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offerThing(Principal principal, @RequestBody ThingBody body) {
        lend.offer(principal.getName(), body.title(), body.details(), body.conditions());
    }

    @PutMapping("/me/things/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeThing(Principal principal, @PathVariable UUID id, @RequestBody ThingBody body) {
        lend.change(principal.getName(), id, body.title(), body.details(), body.conditions(), body.version());
    }

    @DeleteMapping("/me/things/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdrawThing(Principal principal, @PathVariable UUID id) {
        lend.withdraw(principal.getName(), id);
    }

    @PostMapping("/me/things/{id}/loans")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void borrow(Principal principal, @PathVariable UUID id, @RequestBody LoanBody body) {
        lend.ask(principal.getName(), id, body.firstDay(), body.lastDay(), body.message(), body.phone());
    }

    @PostMapping("/me/loans/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        lend.answer(principal.getName(), id, body.accepted(), body.phone());
    }

    @DeleteMapping("/me/loans/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(Principal principal, @PathVariable UUID id) {
        lend.cancel(principal.getName(), id);
    }

    @PostMapping("/me/loans/{id}/confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(Principal principal, @PathVariable UUID id, @RequestBody ConfirmationBody body) {
        lend.confirm(principal.getName(), id, body.back() ? Loan.Status.LENT : Loan.Status.ACCEPTED);
    }

    @PostMapping("/me/loans/{id}/problem")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(Principal principal, @PathVariable UUID id, @RequestBody ProblemBody body) {
        mediate.report(principal.getName(), id, body.text());
    }

    @GetMapping("/me/medicines")
    ResponseEntity<MedicinesResponse> medicines(Principal principal) {
        final CheckMedicinesUseCase.Desk desk = medicines.desk(principal.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new MedicinesResponse(desk.cleared(),
                desk.waiting().stream().map(each -> new MedicineToCheck(each.id(), each.title(), each.details(),
                        each.medicine().expiresOn(), each.medicine().prescription())).toList()));
    }

    @PostMapping("/me/medicines/{id}/check")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void check(Principal principal, @PathVariable UUID id, @RequestBody CheckBody body) {
        if (body.good()) {
            medicines.approve(principal.getName(), id, body.prescription());
        } else {
            medicines.refuse(principal.getName(), id, body.reason());
        }
    }

    /** @param medicine {@code null} for anything else */
    record GiftBody(String title, String details, MedicineBody medicine) {
    }

    /** @param fit closed, in its box, without special control and out of the fridge */
    record MedicineBody(LocalDate expiresOn, boolean prescription, boolean fit) {
    }

    /** @param giftId what the person saw; {@code null} when they ask for something else */
    record NeedBody(UUID giftId, String what, boolean medicine) {
        @Override
        public String toString() {
            return "NeedBody[hidden]";
        }
    }

    record ThingBody(String title, String details, String conditions, int version) {
    }

    record LoanBody(LocalDate firstDay, LocalDate lastDay, String message, String phone) {
        @Override
        public String toString() {
            return "LoanBody[hidden]";
        }
    }

    record AnswerBody(boolean accepted, String phone) {
        @Override
        public String toString() {
            return "AnswerBody[hidden]";
        }
    }

    /** @param back it came back; otherwise it was handed over */
    record ConfirmationBody(boolean back) {
    }

    record ProblemBody(String text) {
        @Override
        public String toString() {
            return "ProblemBody[hidden]";
        }
    }

    /** @param prescription it is handed only to who shows one */
    record CheckBody(boolean good, boolean prescription, String reason) {
    }

    record CatalogueResponse(List<AvailableGift> gifts, List<AvailableThing> things) {
    }

    record AvailableGift(UUID id, String title, String details) {
    }

    record Days(LocalDate firstDay, LocalDate lastDay) {
    }

    /** @param owner {@code null} without a name */
    record AvailableThing(UUID id, String title, String details, String conditions, String owner, boolean mine,
                          List<Days> taken) {
        static AvailableThing of(LendUseCase.Shown given) {
            final Thing thing = given.thing();
            return new AvailableThing(thing.id(), thing.title(), thing.details(), thing.conditions(), given.owner(),
                    given.mine(), given.taken().stream().map(each -> new Days(each.firstDay(), each.lastDay()))
                    .sorted(Comparator.comparing(Days::firstDay)).toList());
        }
    }

    /**
     * @param requirement what the person has to do before taking part; {@code null} when nothing
     * @param lent        what others ask or have of theirs
     * @param borrowed    what they ask or have of others
     */
    record OwnResponse(Requirement requirement, List<OwnGift> gifts, List<OwnNeed> needs, List<OwnThing> things,
                       List<LoanResponse> lent, List<LoanResponse> borrowed) {
    }

    record OwnGift(UUID id, String title, String details, Gift.Status status, boolean atChurch, LocalDate expiresOn,
                   String reason, Instant createdAt) {
        static OwnGift of(Gift gift) {
            return new OwnGift(gift.id(), gift.title(), gift.details(), gift.status(), gift.atChurch(),
                    gift.isMedicine() ? gift.medicine().expiresOn() : null, gift.reason(), gift.createdAt());
        }
    }

    /**
     * @param gift         what they receive; {@code null} until the church chooses it
     * @param ready        they may come for it
     * @param prescription they have to show one
     */
    record OwnNeed(UUID id, String what, boolean medicine, Need.Status status, String gift, boolean ready,
                   boolean prescription, String reason, Instant createdAt) {
        static OwnNeed of(GiveUseCase.Asked given) {
            final Need need = given.need();
            final Gift gift = need.status() == Need.Status.WAITING ? null : given.gift();
            final Delivery delivery = given.delivery();
            return new OwnNeed(need.id(), need.what(), need.medicine(), need.status(),
                    delivery != null ? delivery.describe() : gift == null ? null : gift.title(),
                    gift != null && gift.isReady() || delivery != null,
                    gift != null && gift.isMedicine() && gift.medicine().prescription()
                            || delivery != null && delivery.needsPrescription(), need.reason(),
                    need.createdAt());
        }
    }

    record OwnThing(UUID id, String title, String details, String conditions, Thing.Status status, String reason,
                    int version) {
        static OwnThing of(Thing thing) {
            return new OwnThing(thing.id(), thing.title(), thing.details(), thing.conditions(), thing.status(),
                    thing.reason(), thing.version());
        }
    }

    /**
     * @param other     name of the other person; {@code null} without one
     * @param phone     of the other person; {@code null} when it is not shared
     * @param iSaid     the caller confirmed the step that both have to confirm
     * @param otherSaid and so did the other person
     * @param out       it is not with its owner
     */
    record LoanResponse(UUID id, UUID thingId, String title, String conditions, String other, LocalDate firstDay,
                        LocalDate lastDay, String message, Loan.Status status, boolean iSaid, boolean otherSaid,
                        boolean out, String phone, List<ProblemResponse> problems) {
        static LoanResponse of(LendUseCase.Mine given) {
            final Loan loan = given.loan();
            final boolean lending = given.lending();
            return new LoanResponse(loan.id(), loan.thingId(), given.thing().title(), given.thing().conditions(),
                    given.other(), loan.firstDay(), loan.lastDay(), loan.message(), loan.status(),
                    lending ? loan.ownerSaid() : loan.borrowerSaid(),
                    lending ? loan.borrowerSaid() : loan.ownerSaid(), loan.isOut(),
                    lending ? loan.borrowerPhone() : loan.ownerPhone(), given.problems().stream()
                    .map(each -> ProblemResponse.of(each, each.reporterId().equals(loan.borrowerId()) != lending))
                    .toList());
        }

        @Override
        public String toString() {
            return "LoanResponse[hidden]";
        }
    }

    /** @param outcome what they agreed with a pastor; {@code null} until then */
    record ProblemResponse(String text, boolean mine, Instant createdAt, String outcome) {
        static ProblemResponse of(Problem problem, boolean mine) {
            return new ProblemResponse(problem.text(), mine, problem.createdAt(), problem.outcome());
        }
    }

    /** @param cleared the caller checks medicines */
    record MedicinesResponse(boolean cleared, List<MedicineToCheck> waiting) {
    }

    /** @param prescription who gives it says that it needs one */
    record MedicineToCheck(UUID id, String title, String details, LocalDate expiresOn, boolean prescription) {
    }
}
