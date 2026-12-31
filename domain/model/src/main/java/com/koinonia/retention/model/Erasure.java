package com.koinonia.retention.model;

import java.time.Instant;

/** Evidence of each time that something was erased. */
public record Erasure(Expired kind, int amount, Instant at) {
}
