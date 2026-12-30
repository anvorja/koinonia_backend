package com.koinonia.assistant.model;

import java.util.Objects;

/**
 * What the super administrator decides.
 *
 * @param open    whether people may ask; before that only the super administrator does, to try it
 * @param dollars the most that all the questions of a month may cost
 * @param testing whether the super administrator asks without limits of their own, while they try it
 */
public record AssistantSettings(boolean open, AssistantModel model, int dollars, boolean testing, int version) {
    private static final long UNITS_PER_DOLLAR = 1_000_000_000L;
    private static final int MAX_DOLLARS = 100;
    private static final int PERCENT = 100;

    public AssistantSettings {
        Objects.requireNonNull(model, "model");
        if (dollars < 1 || dollars > MAX_DOLLARS) {
            throw AssistantException.invalid("El tope del mes va de 1 a " + MAX_DOLLARS + " dólares.");
        }
    }

    /** @param tests {@code null} leaves it as it was, for an application from before it existed */
    public AssistantSettings change(boolean opened, AssistantModel chosen, int most, Boolean tests, int seen) {
        if (seen != version) {
            throw AssistantException.changed();
        }
        return new AssistantSettings(opened, chosen, most, tests == null ? testing : tests, version + 1);
    }

    /**
     * @param month spent this month, with what is being answered
     * @param today the part of it that is from today
     * @param next  the most that one more question may cost
     */
    public boolean allows(long month, long today, long next, int dayPercent) {
        final long most = dollars * UNITS_PER_DOLLAR;
        return month + next <= most && today + next <= most / PERCENT * dayPercent;
    }

    public BudgetLevel level(long month) {
        return BudgetLevel.of(month, dollars * UNITS_PER_DOLLAR);
    }
}
