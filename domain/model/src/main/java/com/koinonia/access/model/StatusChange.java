package com.koinonia.access.model;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Suspension or closure of an account, or its end.
 *
 * @param reason    why it was suspended or closed, only for those who may suspend; {@code null} when it works again
 * @param until     when a suspension ends by itself, {@code null} when someone has to end it; or when the data of a
 *                  closed account is erased
 * @param changedBy {@code null} when the time was over
 */
public record StatusChange(UUID accountId, AccountStatus previous, AccountStatus current, String reason,
                           Instant until, UUID changedBy, Instant changedAt) {
    public static final int REASON_MAX = 300;
    /** Time to undo a closure, before the data is erased for ever. */
    public static final int DAYS_TO_REGRET = 30;
    public static final String OWN_WORD = "BORRAR";
    private static final String OWN_REASON = "La persona pidió borrar su cuenta.";
    private static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    private static final Duration LONGEST = Duration.ofDays(366);

    public static StatusChange suspension(UUID accountId, String reason, Instant until, UUID changedBy,
                                          Instant when) {
        final String clean = clean(reason);
        if (until != null && (!until.isAfter(when) || until.isAfter(when.plus(LONGEST)))) {
            throw RoleChangeException.invalidEnd();
        }
        return new StatusChange(accountId, AccountStatus.ACTIVE, AccountStatus.SUSPENDED, clean, until, changedBy,
                when);
    }

    /** @param code of the person, written by who closes the account: it cannot be undone after a while */
    public static StatusChange closure(Account account, String reason, String code, UUID changedBy, Instant when) {
        final String clean = clean(reason);
        if (code == null || !account.code().equalsIgnoreCase(code.strip())) {
            throw RoleChangeException.wrongCode();
        }
        if (account.status() == AccountStatus.CLOSED) {
            throw RoleChangeException.statusUnchanged();
        }
        return new StatusChange(account.id(), account.status(), AccountStatus.CLOSED, clean, regret(when), changedBy,
                when);
    }

    /** @param word that they had to write, because it cannot be undone after a while */
    public static StatusChange ownClosure(Account account, String word, Instant when) {
        if (word == null || !OWN_WORD.equalsIgnoreCase(word.strip())) {
            throw RoleChangeException.wrongWord();
        }
        return new StatusChange(account.id(), account.status(), AccountStatus.CLOSED, OWN_REASON, regret(when),
                account.id(), when);
    }

    /** Whole days: the last one is included. */
    private static Instant regret(Instant when) {
        return when.atZone(CHURCH).toLocalDate().plusDays(DAYS_TO_REGRET + 1L).atStartOfDay(CHURCH).toInstant();
    }

    /** The person stopped their own account. */
    public boolean own() {
        return accountId.equals(changedBy);
    }

    public static StatusChange reopening(UUID accountId, UUID changedBy, Instant when) {
        return new StatusChange(accountId, AccountStatus.CLOSED, AccountStatus.ACTIVE, null, null, changedBy, when);
    }

    public static StatusChange reactivation(UUID accountId, UUID changedBy, Instant when) {
        return new StatusChange(accountId, AccountStatus.SUSPENDED, AccountStatus.ACTIVE, null, null, changedBy, when);
    }

    /** The time of the suspension is over. */
    public static StatusChange lapse(UUID accountId, Instant when) {
        return reactivation(accountId, null, when);
    }

    private static String clean(String reason) {
        final String clean = reason == null ? "" : reason.strip();
        if (clean.isEmpty() || clean.length() > REASON_MAX) {
            throw RoleChangeException.invalidReason();
        }
        return clean;
    }
}
