package com.koinonia.assistant.model;

/** How close the month is to its limit. */
public enum BudgetLevel {
    NORMAL,
    /** From 70 %. */
    ALERT,
    /** From 85 %: each question costs less, because it carries fewer texts. */
    ECONOMY,
    /** Nothing goes to a company. What the church already wrote is still answered. */
    CLOSED;

    private static final int PERCENT = 100;
    private static final int ALERT_FROM = 70;
    private static final int ECONOMY_FROM = 85;

    static BudgetLevel of(long spent, long most) {
        if (spent >= most) {
            return CLOSED;
        }
        final long used = spent * PERCENT / most;
        if (used >= ECONOMY_FROM) {
            return ECONOMY;
        }
        return used >= ALERT_FROM ? ALERT : NORMAL;
    }
}
