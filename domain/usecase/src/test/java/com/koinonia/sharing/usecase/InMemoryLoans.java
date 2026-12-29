package com.koinonia.sharing.usecase;

import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Problem;
import com.koinonia.sharing.model.SharingEvent;
import com.koinonia.sharing.model.Thing;
import com.koinonia.sharing.model.gateways.LoanRepository;
import com.koinonia.sharing.model.gateways.SharingLog;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryLoans implements LoanRepository, SharingLog {
    final Map<UUID, Thing> things = new LinkedHashMap<>();
    final Map<UUID, Loan> loans = new LinkedHashMap<>();
    final Map<UUID, Problem> problems = new LinkedHashMap<>();
    final List<SharingEvent> log = new ArrayList<>();

    @Override
    public Optional<Thing> findForChange(UUID id) {
        return Optional.ofNullable(things.get(id));
    }

    @Override
    public List<Thing> findAll(Collection<UUID> ids) {
        return things.values().stream().filter(each -> ids.contains(each.id())).toList();
    }

    @Override
    public List<Thing> findByOwner(UUID accountId) {
        return things.values().stream().filter(each -> each.ownerId().equals(accountId)).toList();
    }

    @Override
    public List<Thing> findOpen() {
        return things.values().stream().filter(each -> each.status() == Thing.Status.WAITING
                || each.isAvailable()).toList();
    }

    @Override
    public void add(Thing thing) {
        things.put(thing.id(), thing);
    }

    @Override
    public boolean update(Thing thing) {
        return things.get(thing.id()).version() == thing.version() - 1 && things.put(thing.id(), thing) != null;
    }

    @Override
    public void delete(UUID id) {
        things.remove(id);
        List.copyOf(loans.values()).stream().filter(each -> each.thingId().equals(id))
                .forEach(each -> deleteLoan(each.id()));
    }

    @Override
    public Optional<Loan> findLoan(UUID id) {
        return Optional.ofNullable(loans.get(id));
    }

    @Override
    public List<Loan> findLoans(Collection<UUID> thingIds) {
        return loans.values().stream().filter(each -> thingIds.contains(each.thingId())).toList();
    }

    @Override
    public List<Loan> findByBorrower(UUID accountId) {
        return loans.values().stream().filter(each -> each.borrowerId().equals(accountId)).toList();
    }

    @Override
    public List<Loan> findOpenLoans() {
        return loans.values().stream().filter(Loan::isOpen).toList();
    }

    @Override
    public void addLoan(Loan loan) {
        loans.put(loan.id(), loan);
    }

    @Override
    public boolean updateLoan(Loan loan) {
        return loans.get(loan.id()).version() == loan.version() - 1 && loans.put(loan.id(), loan) != null;
    }

    @Override
    public void deleteLoan(UUID id) {
        loans.remove(id);
        problems.values().removeIf(each -> each.loanId().equals(id));
    }

    @Override
    public void addProblem(Problem problem) {
        problems.put(problem.id(), problem);
    }

    @Override
    public Optional<Problem> findProblem(UUID id) {
        return Optional.ofNullable(problems.get(id));
    }

    @Override
    public List<Problem> findProblems(Collection<UUID> loanIds) {
        return problems.values().stream().filter(each -> loanIds.contains(each.loanId())).toList();
    }

    @Override
    public List<Problem> findOpenProblems() {
        return problems.values().stream().filter(each -> !each.isReviewed()).toList();
    }

    @Override
    public boolean review(Problem problem) {
        return problems.put(problem.id(), problem) != null;
    }

    @Override
    public int deleteBefore(Instant ended, Instant forgotten) {
        final int before = loans.size();
        loans.values().removeIf(each -> !each.isOpen() && each.changedAt().isBefore(ended));
        return before - loans.size();
    }

    @Override
    public void add(SharingEvent event) {
        log.add(event);
    }
}
