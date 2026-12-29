package com.koinonia.sharing.usecase;

import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Problem;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.model.gateways.LoanRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** For who lends and who borrows. The rest of the community sees the days that are taken, never by whom. */
public class LendUseCase {
    static final int MAX_THINGS = 20;
    static final int MAX_LOANS = 5;

    private final KeepSharingUseCase keep;
    private final LoanRepository loans;
    private final UnitOfWork unitOfWork;

    public LendUseCase(KeepSharingUseCase keep, LoanRepository loans, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.loans = loans;
        this.unitOfWork = unitOfWork;
    }

    public List<Shown> available(String subject) {
        final UUID caller = keep.community(subject);
        final List<Thing> things = loans.findOpen().stream().filter(Thing::isAvailable)
                .filter(each -> keep.mayMeet(caller, each.ownerId())).toList();
        final Map<UUID, List<Loan>> taken = loans.findLoans(things.stream().map(Thing::id).toList()).stream()
                .filter(Loan::takesDays).collect(Collectors.groupingBy(Loan::thingId));
        final Map<UUID, String> names = keep.names(things.stream().map(Thing::ownerId).toList());
        return things.stream().map(each -> new Shown(each, names.get(each.ownerId()), each.ownerId().equals(caller),
                taken.getOrDefault(each.id(), List.of()))).toList();
    }

    public Own own(String subject) {
        final UUID caller = keep.caller(subject);
        final List<Thing> things = loans.findByOwner(caller);
        final List<Loan> lent = loans.findLoans(things.stream().map(Thing::id).toList());
        final List<Loan> borrowed = loans.findByBorrower(caller);
        final Map<UUID, Thing> byId = Stream.concat(things.stream(),
                loans.findAll(borrowed.stream().map(Loan::thingId).distinct().toList()).stream())
                .collect(Collectors.toMap(Thing::id, Function.identity(), (one, same) -> one));
        final Map<UUID, List<Problem>> problems = loans.findProblems(Stream.concat(lent.stream(), borrowed.stream())
                .map(Loan::id).distinct().toList()).stream().collect(Collectors.groupingBy(Problem::loanId));
        final Map<UUID, String> names = keep.names(Stream.concat(lent.stream().map(Loan::borrowerId),
                borrowed.stream().map(each -> byId.get(each.thingId()).ownerId())).toList());
        return new Own(things, lent.stream().map(each -> new Mine(each, byId.get(each.thingId()),
                names.get(each.borrowerId()), true, problems.getOrDefault(each.id(), List.of()))).toList(),
                borrowed.stream().map(each -> new Mine(each, byId.get(each.thingId()),
                        names.get(byId.get(each.thingId()).ownerId()), false,
                        problems.getOrDefault(each.id(), List.of()))).toList());
    }

    public void offer(String subject, String title, String details, String conditions) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            if (loans.findByOwner(caller).size() >= MAX_THINGS) {
                throw SharingException.tooMany(MAX_THINGS);
            }
            final Thing thing = Thing.offer(caller, title, details, conditions, keep.now());
            loans.add(thing);
            keep.log(thing.id(), Kind.THING_OFFERED, caller);
            keep.tellOffice(caller);
            return thing;
        });
    }

    /** The loans go on with what was agreed. The office reads the new text before the community. */
    public void change(String subject, UUID id, String title, String details, String conditions, int version) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Thing thing = own(caller, id);
            KeepSharingUseCase.require(thing.version() == version
                    && loans.update(thing.change(title, details, conditions, keep.now())));
            keep.log(id, Kind.THING_CHANGED, caller);
            keep.tellOffice(caller);
            return thing;
        });
    }

    public void withdraw(String subject, UUID id) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            withdraw(own(caller, id), caller);
            return id;
        });
    }

    /**
     * With the thing locked. If someone has it now, it stays for both until it comes back, and what went wrong until a
     * pastor attends it.
     */
    void withdraw(Thing thing, UUID by) {
        final List<Loan> all = loans.findLoans(List.of(thing.id()));
        all.stream().filter(each -> each.isOpen() && !each.isOut()).forEach(each -> {
            save(each.cancel(keep.now()), Kind.LOAN_CANCELLED, by);
            keep.tell(NoticeKind.SHARING_CHANGED, each.borrowerId());
        });
        if (all.stream().anyMatch(Loan::isOut) || hasOpenProblem(all)) {
            KeepSharingUseCase.require(loans.update(thing.withdraw(keep.now())));
        } else {
            loans.delete(thing.id());
        }
        keep.log(thing.id(), Kind.THING_WITHDRAWN, by);
    }

    private boolean hasOpenProblem(List<Loan> some) {
        return loans.findProblems(some.stream().map(Loan::id).toList()).stream().anyMatch(each -> !each.isReviewed());
    }

    public void ask(String subject, UUID thingId, LocalDate first, LocalDate last, String message, String phone) {
        final UUID caller = keep.ready(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Thing thing = loans.findForChange(thingId).filter(each -> each.isAvailable()
                    && !each.ownerId().equals(caller) && keep.mayMeet(caller, each.ownerId()))
                    .orElseThrow(SharingException::notFound);
            final Loan asked = Loan.ask(thingId, caller, first, last, message, phone, keep.now());
            final List<Loan> open = loans.findByBorrower(caller).stream().filter(Loan::isOpen).toList();
            if (open.size() >= MAX_LOANS) {
                throw SharingException.tooMany(MAX_LOANS);
            }
            if (open.stream().anyMatch(each -> each.thingId().equals(thingId)
                    && each.overlaps(first, last, keep.today()))) {
                throw SharingException.invalid("Ya pediste esto para esos días.");
            }
            requireFree(asked);
            loans.addLoan(asked);
            keep.log(asked.id(), Kind.LOAN_ASKED, caller);
            keep.tell(NoticeKind.LOAN_ASKED, thing.ownerId());
            return asked;
        });
    }

    /** Whoever asked for some of those days receives a no at once. */
    public void answer(String subject, UUID loanId, boolean yes, String phone) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Held held = held(loanId);
            if (!held.thing().ownerId().equals(caller)) {
                throw SharingException.notFound();
            }
            final Loan loan = held.loan();
            if (yes) {
                if (!keep.mayMeet(caller, loan.borrowerId())) {
                    throw SharingException.changed();
                }
                final Loan accepted = loan.accept(phone, keep.now());
                requireFree(loan);
                save(accepted, Kind.LOAN_ACCEPTED, caller);
                loans.findLoans(List.of(held.thing().id())).stream()
                        .filter(each -> each.status() == Loan.Status.ASKED && !each.id().equals(loanId)
                                && each.overlaps(loan.firstDay(), loan.lastDay(), keep.today()))
                        .forEach(each -> decline(each, caller));
                keep.tell(NoticeKind.SHARING_CHANGED, loan.borrowerId());
            } else {
                decline(loan, caller);
            }
            return loan;
        });
    }

    /** Either of them, before it is handed over. */
    public void cancel(String subject, UUID loanId) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Held held = held(caller, loanId);
            save(held.loan().cancel(keep.now()), Kind.LOAN_CANCELLED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, held.other(caller));
            return held;
        });
    }

    /** Both say that it was handed over and, later, both say that it came back. */
    public void confirm(String subject, UUID loanId, Loan.Status seen) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Held held = held(caller, loanId);
            // Without this, a repeated tap on "handed over" could say that it came back.
            KeepSharingUseCase.require(held.loan().status() == seen);
            final Loan next = held.loan().confirm(caller, keep.now());
            finish(held.thing(), next, Kind.LOAN_CONFIRMED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, held.other(caller));
            return next;
        });
    }

    /** Stores a loan and, when it ended, deletes what waited only for that. */
    void finish(Thing thing, Loan loan, Kind kind, UUID by) {
        save(loan, kind, by);
        if (loan.status() != Loan.Status.BACK) {
            return;
        }
        if (loan.forget()) {
            loans.deleteLoan(loan.id());
        }
        if (thing.status() == Thing.Status.WITHDRAWN && loan.forget()
                && loans.findLoans(List.of(thing.id())).stream().noneMatch(Loan::isOpen)) {
            loans.delete(thing.id());
        }
    }

    void decline(Loan loan, UUID by) {
        save(loan.decline(keep.now()), Kind.LOAN_DECLINED, by);
        keep.tell(NoticeKind.SHARING_CHANGED, loan.borrowerId());
    }

    void save(Loan loan, Kind kind, UUID by) {
        KeepSharingUseCase.require(loans.updateLoan(loan));
        keep.log(loan.id(), kind, by);
    }

    /** With the thing locked: nobody else takes those days meanwhile. */
    private void requireFree(Loan wanted) {
        if (loans.findLoans(List.of(wanted.thingId())).stream().anyMatch(each -> each.takesDays()
                && each.overlaps(wanted.firstDay(), wanted.lastDay(), keep.today()))) {
            throw SharingException.daysTaken();
        }
    }

    private Thing own(UUID caller, UUID id) {
        return loans.findForChange(id).filter(each -> each.ownerId().equals(caller)
                && each.status() != Thing.Status.WITHDRAWN).orElseThrow(SharingException::notFound);
    }

    /** With the thing locked, which also stops anyone from changing the loan. */
    Held held(UUID loanId) {
        final Thing thing = loans.findLoan(loanId).flatMap(each -> loans.findForChange(each.thingId()))
                .orElseThrow(SharingException::notFound);
        return new Held(thing, loans.findLoan(loanId).orElseThrow(SharingException::notFound));
    }

    Held held(UUID caller, UUID loanId) {
        final Held held = held(loanId);
        if (!held.isOf(caller)) {
            throw SharingException.notFound();
        }
        return held;
    }

    record Held(Thing thing, Loan loan) {
        boolean isOf(UUID who) {
            return who.equals(thing.ownerId()) || who.equals(loan.borrowerId());
        }

        UUID other(UUID who) {
            return who.equals(thing.ownerId()) ? loan.borrowerId() : thing.ownerId();
        }
    }

    /** @param taken the loans that take days, to show when and never who */
    public record Shown(Thing thing, String owner, boolean mine, List<Loan> taken) {
    }

    /** @param other name of the other person; {@code null} without one */
    public record Mine(Loan loan, Thing thing, String other, boolean lending, List<Problem> problems) {
    }

    public record Own(List<Thing> things, List<Mine> lent, List<Mine> borrowed) {
    }
}
