package com.koinonia.sharing.usecase;

import com.koinonia.access.NeedsOffice;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Problem;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.gateways.LoanRepository;
import com.koinonia.sharing.usecase.LendUseCase.Held;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Something was damaged or did not come back, and a pastor helps both to talk about it. */
public class MediateLoansUseCase {
    private final KeepSharingUseCase keep;
    private final NeedsOffice office;
    private final LendUseCase lend;
    private final LoanRepository loans;
    private final UnitOfWork unitOfWork;

    public MediateLoansUseCase(KeepSharingUseCase keep, NeedsOffice office, LendUseCase lend, LoanRepository loans,
                               UnitOfWork unitOfWork) {
        this.keep = keep;
        this.office = office;
        this.lend = lend;
        this.loans = loans;
        this.unitOfWork = unitOfWork;
    }

    public void report(String subject, UUID loanId, String text) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Held held = lend.held(caller, loanId);
            if (loans.findProblems(List.of(loanId)).stream()
                    .anyMatch(each -> !each.isReviewed() && each.reporterId().equals(caller))) {
                throw SharingException.invalid("Ya lo contaste. Un pastor va a hablar con ustedes.");
            }
            loans.addProblem(Problem.report(held.loan(), caller, text, keep.now()));
            keep.log(loanId, Kind.PROBLEM_REPORTED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, held.other(caller));
            keep.tellPastors(caller, held.other(caller));
            return loanId;
        });
    }

    /** Empty for whoever is not a pastor, because the secretary uses the same page. */
    public List<Case> cases(String subject) {
        if (!office.isPastor(subject)) {
            return List.of();
        }
        final UUID caller = office.pastor(subject).id();
        return loans.findOpenProblems().stream().map(each -> {
            final var loan = loans.findLoan(each.loanId()).orElseThrow(SharingException::notFound);
            final var thing = loans.findAll(List.of(loan.thingId())).getFirst();
            final Map<UUID, String> names = keep.names(List.of(thing.ownerId(), loan.borrowerId()));
            return new Case(each, new Held(thing, loan), names.get(thing.ownerId()), names.get(loan.borrowerId()));
        }).filter(each -> !each.held.isOf(caller)).toList();
    }

    /** @param ended both agree that nothing else has to come back */
    public void review(String subject, UUID problemId, String outcome, boolean ended) {
        final UUID caller = office.pastor(subject).id();
        unitOfWork.run(() -> {
            final Problem seen = loans.findProblem(problemId).orElseThrow(SharingException::notFound);
            final Held held = lend.held(seen.loanId());
            if (held.isOf(caller)) {
                throw SharingException.someoneElse();
            }
            KeepSharingUseCase.require(loans.review(seen.review(caller, outcome, keep.now())));
            keep.log(seen.loanId(), Kind.PROBLEM_REVIEWED, caller);
            if (ended && held.loan().isOut()) {
                lend.finish(held.thing(), held.loan().settle(keep.now()), Kind.LOAN_SETTLED, caller);
            }
            keep.tell(NoticeKind.SHARING_CHANGED, List.of(held.thing().ownerId(), held.loan().borrowerId()));
            return seen;
        });
    }

    public static final class Case {
        private final Problem problem;
        private final Held held;
        private final String owner;
        private final String borrower;

        Case(Problem problem, Held held, String owner, String borrower) {
            this.problem = problem;
            this.held = held;
            this.owner = owner;
            this.borrower = borrower;
        }

        public Problem problem() {
            return problem;
        }

        public String title() {
            return held.thing().title();
        }

        /** It did not come back yet. */
        public boolean isOut() {
            return held.loan().isOut();
        }

        /** {@code null} without a name. */
        public String owner() {
            return owner;
        }

        public String borrower() {
            return borrower;
        }

        public boolean isFromOwner() {
            return problem.reporterId().equals(held.thing().ownerId());
        }
    }
}
