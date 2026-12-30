package com.koinonia.assistant.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * How much the assistant may be used, and what happens to who insists on what it does not answer.
 *
 * @param minute         questions of one person in a minute
 * @param hour           and in an hour
 * @param day            and in a day
 * @param companyDay     questions of one person that a company may answer in a day: the rest is answered here
 * @param strangerDay    the same for someone that the church has not verified: anyone may open many accounts
 * @param strangersDay   and for all of them together
 * @param churchMinute   questions of everyone in a minute
 * @param churchTogether questions that a company may be answering at once
 * @param dayPercent     how much of the limit of the month may be spent in one day
 * @param strikes        refused questions that pause the assistant for a person
 * @param strikesWithin  while they count together
 * @param pauses         how long the first pause lasts, and each one after it
 */
public record Protection(int minute, int hour, int day, int companyDay, int strangerDay, int strangersDay,
                         int churchMinute, int churchTogether,
                         int dayPercent, int strikes, Duration strikesWithin, List<Duration> pauses) {
    /** For how long a pause makes the next one longer. The policy says it: change both. */
    public static final Duration REMEMBERED = Duration.ofDays(7);
    private static final int PERCENT = 100;

    public Protection {
        if (minute < 1 || hour < 1 || day < 1 || companyDay < 1 || strangerDay < 1 || strangersDay < 1
                || churchMinute < 1 || churchTogether < 1 || dayPercent < 1 || dayPercent > PERCENT || strikes < 1
                || !strikesWithin.isPositive() || pauses.isEmpty()) {
            throw new IllegalArgumentException("Every limit of the assistant has to be positive");
        }
        pauses = List.copyOf(pauses);
    }

    public Instant pauseUntil(int before, Instant now) {
        return now.plus(pauses.get(Math.min(before, pauses.size() - 1)));
    }

    public Duration longestPause() {
        return pauses.getLast();
    }
}
