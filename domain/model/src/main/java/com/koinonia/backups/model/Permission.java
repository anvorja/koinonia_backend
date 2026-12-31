package com.koinonia.backups.model;

import java.time.Instant;

/** @param device the one that confirmed it */
public record Permission(Instant until, String device) {
}
