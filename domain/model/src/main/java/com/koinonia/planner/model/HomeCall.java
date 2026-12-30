package com.koinonia.planner.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The church asks everyone, and nobody in particular, whether they would offer their home in some part of the city. */
public record HomeCall(UUID id, String area, UUID by, Instant when, LocalDate lastDay) {
    private static final int DAYS = 30;

    public static HomeCall of(String area, UUID by, Instant now, LocalDate today) {
        return new HomeCall(UUID.randomUUID(), area, by, now, today.plusDays(DAYS));
    }
}
