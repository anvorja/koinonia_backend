package com.koinonia.sharing.usecase;

import com.koinonia.notices.NoticeKind;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.model.gateways.GiftRepository;
import com.koinonia.sharing.model.gateways.LoanRepository;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import com.koinonia.sharing.usecase.LendUseCase.Held;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/** Nothing waits forgotten, and nothing is kept longer than the policy says. */
public class ReviewSharingUseCase implements PersonalDataHolder {
    static final Duration KEPT = Duration.ofDays(90);
    static final Duration UNATTENDED = Duration.ofDays(180);
    /** The record that an institution signs, and what was in the inventory. */
    static final Duration RECORDS = Duration.ofDays(5 * 365L);
    static final int WARN_DAYS = 30;
    private static final int REMIND_EVERY = 7;

    private final KeepSharingUseCase keep;
    private final GiveUseCase give;
    private final LendUseCase lend;
    private final GiftRepository gifts;
    private final LoanRepository loans;
    private final KeepStoreUseCase store;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public ReviewSharingUseCase(KeepSharingUseCase keep, GiveUseCase give, LendUseCase lend, GiftRepository gifts,
                                LoanRepository loans, KeepStoreUseCase store, SupplyRepository supplies,
                                UnitOfWork unitOfWork) {
        this.keep = keep;
        this.give = give;
        this.lend = lend;
        this.gifts = gifts;
        this.loans = loans;
        this.store = store;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    /** Runs in the transaction that withdraws the consent. What is not with its owner stays until it is. */
    @Override
    public void erase(UUID accountId) {
        gifts.findByGiver(accountId).stream().map(Gift::id).sorted()
                .forEach(id -> gifts.findForChange(id).ifPresent(gift -> give.forget(gift, accountId)));
        gifts.findNeedsOf(accountId).stream().map(Need::id).sorted()
                .forEach(id -> give.lock(id).ifPresent(pair -> give.forget(pair, accountId)));
        // What they brought stays in the inventory, without their name.
        supplies.findOffersOf(accountId).forEach(each -> supplies.deleteOffer(each.id()));
        loans.findByOwner(accountId).stream().map(Thing::id).sorted()
                .forEach(id -> loans.findForChange(id).ifPresent(thing -> eraseThing(thing, accountId)));
        loans.findByBorrower(accountId).stream().map(Loan::id).sorted()
                .forEach(id -> eraseBorrowed(lend.held(id), accountId));
        keep.log(accountId, Kind.ERASED, accountId);
    }

    private void eraseThing(Thing thing, UUID owner) {
        lend.withdraw(thing, owner);
        final List<Loan> out = loans.findLoans(List.of(thing.id())).stream().filter(Loan::isOut).toList();
        if (out.isEmpty()) {
            loans.delete(thing.id());
            return;
        }
        loans.findLoans(List.of(thing.id())).stream().filter(each -> !each.isOut())
                .forEach(each -> loans.deleteLoan(each.id()));
        out.forEach(each -> KeepSharingUseCase.require(loans.updateLoan(each.forgetting(owner, keep.now()))));
    }

    private void eraseBorrowed(Held held, UUID borrower) {
        final Loan loan = held.loan();
        if (loan.isOut()) {
            KeepSharingUseCase.require(loans.updateLoan(loan.forgetting(borrower, keep.now())));
            return;
        }
        if (loan.isOpen()) {
            keep.tell(NoticeKind.SHARING_CHANGED, held.thing().ownerId());
        }
        loans.deleteLoan(loan.id());
    }

    /** @return how many changed, were reminded or deleted */
    public int review() {
        final int putBack = putBackForgotten();
        final int deleted = putBack + warn() + unitOfWork.run(() ->
                gifts.deleteBefore(keep.now().minus(KEPT), keep.now().minus(UNATTENDED))
                        + loans.deleteBefore(keep.now().minus(KEPT), keep.now().minus(UNATTENDED))
                        + supplies.deleteBefore(keep.now().minus(KEPT), keep.now().minus(UNATTENDED),
                        keep.now().minus(RECORDS)));
        return deleted + (int) loans.findOpenLoans().stream().filter(each -> isLate(each, keep.today()))
                .filter(each -> unitOfWork.run(() -> follow(lend.held(each.id())))).count();
    }

    /** Nobody came for it: others may need it. */
    private int putBackForgotten() {
        return (int) gifts.findOpenNeeds().stream().filter(this::isForgotten)
                .filter(each -> unitOfWork.run(() -> give.lock(each.id()).filter(pair -> isForgotten(pair.need()))
                        .map(pair -> {
                            give.forget(pair, null);
                            return true;
                        }).orElse(false))).count();
    }

    private boolean isForgotten(Need need) {
        return need.status() == Need.Status.ASSIGNED && need.deliveryId() != null
                && need.changedAt().isBefore(keep.now().minus(UNATTENDED));
    }

    /** Once for each lot, and a single notice for all of them. */
    private int warn() {
        return unitOfWork.run(() -> {
            final List<Lot> soon = supplies.findLots().stream()
                    .filter(each -> !each.warned() && ManageStoreUseCase.isSoon(each, keep.today()))
                    .map(Lot::id).sorted().flatMap(id -> supplies.findLotForChange(id).stream())
                    .filter(each -> !each.warned() && supplies.updateLot(each.warn(keep.now()))).toList();
            for (final boolean medicine : new boolean[] {false, true}) {
                if (soon.stream().anyMatch(each -> each.supply().isMedicine() == medicine)) {
                    store.tellTeam(medicine, null);
                }
            }
            return soon.size();
        });
    }

    private static boolean isLate(Loan loan, LocalDate today) {
        return loan.status() == Loan.Status.ASKED ? loan.firstDay().isBefore(today) : loan.lastDay().isBefore(today);
    }

    private boolean follow(Held held) {
        final Loan loan = held.loan();
        final LocalDate today = keep.today();
        if (!loan.isOpen() || !isLate(loan, today)) {
            return false;
        }
        if (loan.status() == Loan.Status.ASKED) {
            lend.decline(loan, null);
            return true;
        }
        final List<UUID> both = List.of(held.thing().ownerId(), loan.borrowerId());
        if (!loan.isOut()) {
            // Nobody said that it was handed over, and those days are over.
            lend.save(loan.cancel(keep.now()), Kind.LOAN_CANCELLED, null);
        } else if (ChronoUnit.DAYS.between(loan.lastDay(), today) % REMIND_EVERY != 1) {
            return false;
        }
        keep.tell(NoticeKind.SHARING_CHANGED, both);
        return true;
    }
}
