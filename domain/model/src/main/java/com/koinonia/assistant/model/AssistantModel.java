package com.koinonia.assistant.model;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * What the super administrator may choose, with the price that each company publishes. The unit is a thousandth of a
 * millionth of a dollar for each token, so a price per million tokens in dollars is multiplied by a thousand.
 */
public enum AssistantModel {
    CLAUDE_HAIKU("Anthropic", "Claude Haiku 5.5", "claude-haiku-5-5", new Price(100, 10, 125, 500)) {
        /** Above this size each token costs five times more. */
        @Override
        long factor(Tokens tokens, Instant at) {
            return tokens.read() > LONG_PROMPT ? 5 : 1;
        }

        @Override
        public boolean tellsBalance() {
            return false;
        }
    },
    /** Without its reasoning, which costs more and takes longer. */
    DEEPSEEK_FLASH("DeepSeek", "DeepSeek Flash", "deepseek-flash", new Price(150, 3, 150, 600)) {
        /** Twice as much in the working hours of China. Its holidays are cheaper, and here they count as any day. */
        @Override
        long factor(Tokens tokens, Instant at) {
            final ZonedDateTime when = at.atZone(ZoneOffset.UTC);
            final int hour = when.getHour();
            final boolean weekend = when.getDayOfWeek().compareTo(DayOfWeek.FRIDAY) > 0;
            return !weekend && (hour >= 1 && hour < 4 || hour >= 6 && hour < 10) ? 2 : 1;
        }
    };

    private static final int LONG_PROMPT = 100_000;
    private static final int DEAREST = 5;

    private final String company;
    private final String title;
    private final String id;
    private final Price price;

    AssistantModel(String company, String title, String id, Price price) {
        this.company = company;
        this.title = title;
        this.id = id;
        this.price = price;
    }

    /** Whether the company says what is left with the same key that pays the questions. */
    public boolean tellsBalance() {
        return true;
    }

    abstract long factor(Tokens tokens, Instant at);

    public String company() {
        return company;
    }

    public String title() {
        return title;
    }

    /** How the company names it. */
    public String id() {
        return id;
    }

    public long cost(Tokens tokens, Instant at) {
        return factor(tokens, at) * (tokens.fresh() * price.fresh + tokens.cached() * price.cached
                + tokens.stored() * price.stored + tokens.written() * price.written);
    }

    /** The most that a question can cost, before asking it. In Spanish a token has more than two letters. */
    public long atMost(int letters, int answerTokens) {
        return DEAREST * (letters * Math.max(price.fresh, price.stored) / 2 + answerTokens * price.written);
    }

    private record Price(long fresh, long cached, long stored, long written) {
    }
}
