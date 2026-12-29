package com.koinonia.sharing.model.gateways;

import com.koinonia.sharing.model.Loan;
import com.koinonia.sharing.model.Problem;
import com.koinonia.sharing.model.Thing;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Things to lend and their loans. Lock the thing before any of its loans. */
public interface LoanRepository {
    /** Nobody else changes it, nor its loans, until the current transaction ends. */
    Optional<Thing> findForChange(UUID id);

    List<Thing> findAll(Collection<UUID> ids);

    List<Thing> findByOwner(UUID accountId);

    /** Those that wait for the office and those that may be asked for. */
    List<Thing> findOpen();

    void add(Thing thing);

    /** @return {@code false} when someone changed it before */
    boolean update(Thing thing);

    /** With its loans. */
    void delete(UUID id);

    Optional<Loan> findLoan(UUID id);

    /** The newest first. */
    List<Loan> findLoans(Collection<UUID> thingIds);

    List<Loan> findByBorrower(UUID accountId);

    List<Loan> findOpenLoans();

    void addLoan(Loan loan);

    boolean updateLoan(Loan loan);

    void deleteLoan(UUID id);

    void addProblem(Problem problem);

    Optional<Problem> findProblem(UUID id);

    List<Problem> findProblems(Collection<UUID> loanIds);

    /** Those that no pastor attended. */
    List<Problem> findOpenProblems();

    /** @return {@code false} when someone attended it before */
    boolean review(Problem problem);

    /**
     * @param ended     what ended before is deleted
     * @param forgotten and so are the things that nobody asked for since then
     */
    int deleteBefore(Instant ended, Instant forgotten);
}
