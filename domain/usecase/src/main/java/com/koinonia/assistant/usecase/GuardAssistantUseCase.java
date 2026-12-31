package com.koinonia.assistant.usecase;

import com.koinonia.assistant.model.AssistantBusyException;
import com.koinonia.assistant.model.Period;
import com.koinonia.assistant.model.Protection;
import com.koinonia.assistant.model.Tally;
import com.koinonia.assistant.model.gateways.GuardRepository;
import com.koinonia.assistant.model.gateways.TallyRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Stops who asks too much or insists on what is not answered. If what it needs cannot be read or written it fails, and
 * the question ends there: nothing is ever spent without having been counted.
 */
public class GuardAssistantUseCase {
    /** Longer than what a company may take. */
    private static final Duration TURN = Duration.ofSeconds(40);
    private static final Duration SOON = Duration.ofSeconds(5);
    private static final Duration COUNTED = Duration.ofDays(2);
    private static final UUID EVERYONE = new UUID(0, 0);
    private static final UUID STRANGERS = new UUID(0, 1);

    private final GuardRepository guard;
    private final TallyRepository tallies;
    private final Protection limits;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public GuardAssistantUseCase(GuardRepository guard, TallyRepository tallies, Protection limits,
                                 UnitOfWork unitOfWork, Clock clock) {
        this.guard = guard;
        this.tallies = tallies;
        this.limits = limits;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** {@code null} when there is no pause. */
    Instant pausedUntil(UUID account) {
        return guard.pausedUntil(account, clock.instant()).orElse(null);
    }

    /** The first thing of all, before reading the question. */
    void admit(UUID account) {
        final Instant now = clock.instant();
        final Instant until = pausedUntil(account);
        if (until != null) {
            count(Tally.BLOCKED);
            throw AssistantBusyException.paused(until, now);
        }
        count(Tally.ASKED);
        try {
            limit(account, Period.MINUTE, limits.minute());
            limit(account, Period.HOUR, limits.hour());
            limit(account, Period.DAY, limits.day());
            limit(EVERYONE, Period.MINUTE, limits.churchMinute());
        } catch (AssistantBusyException tooMany) {
            count(Tally.LIMITED);
            throw tooMany;
        }
    }

    /** Who tries the assistant before opening it has no limits of their own, but shares those of everyone. */
    void admitTester() {
        limit(EVERYONE, Period.MINUTE, limits.churchMinute());
    }

    private void limit(UUID owner, Period period, int most) {
        final Instant now = clock.instant();
        final GuardRepository.Count count = guard.add(owner, period, now);
        if (count.made() > most) {
            throw AssistantBusyException.tooMany(period,
                    Duration.between(now, count.startedAt().plus(period.length())));
        }
    }

    /** @param verified the church knows who they are; the others share very little, however many they are */
    boolean mayAskCompany(UUID account, boolean verified) {
        final Instant now = clock.instant();
        final int made = guard.add(account, Period.COMPANY_DAY, now).made();
        return verified ? made <= limits.companyDay() : made <= limits.strangerDay()
                && guard.add(STRANGERS, Period.COMPANY_DAY, now).made() <= limits.strangersDay();
    }

    /** Inside the transaction that locks the settings. */
    void enter(UUID account, UUID turn) {
        final Instant now = clock.instant();
        if (!guard.enter(account, turn, now, now.plus(TURN), limits.churchTogether())) {
            throw AssistantBusyException.together(SOON);
        }
    }

    void leave(UUID turn) {
        guard.leave(turn);
    }

    /**
     * Counts a question that is clearly not allowed.
     *
     * @return how many are left before a pause
     */
    int strike(UUID account) {
        final Instant now = clock.instant();
        // Two at once wait for each other, so together they never start two pauses.
        final Outcome outcome = unitOfWork.run(() -> {
            final int made = guard.strike(account, limits.strikesWithin(), now);
            if (made < limits.strikes()) {
                return new Outcome(limits.strikes() - made, null);
            }
            final Instant end = limits.pauseUntil(guard.pausesSince(account, now.minus(Protection.REMEMBERED)), now);
            guard.pause(account, now, end);
            return new Outcome(0, end);
        });
        if (outcome.until == null) {
            return outcome.left;
        }
        count(Tally.PAUSED);
        throw AssistantBusyException.paused(outcome.until, now);
    }

    int dayPercent() {
        return limits.dayPercent();
    }

    void count(Tally what) {
        count(what, 1);
    }

    void count(Tally what, long amount) {
        tallies.add(today(), what, amount);
    }

    List<TallyRepository.Total> totals(int days) {
        return tallies.since(today().minusDays(days));
    }

    /** Only what is seen: the money and the limits of each person go on. */
    void restart(UUID by) {
        tallies.restart(by, clock.instant());
    }

    /** {@code null} when they were never seen from zero. */
    Instant restartedAt() {
        return tallies.restartedAt().orElse(null);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), AskAssistantUseCase.CHURCH);
    }

    public void forgetOld() {
        final Instant now = clock.instant();
        guard.forget(now.minus(Protection.REMEMBERED), now.minus(COUNTED));
    }

    private record Outcome(int left, Instant until) {
    }
}
