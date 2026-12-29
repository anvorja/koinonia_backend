package com.koinonia.learning.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone who signed up. The first ones have a place and the rest wait: when one leaves, the next one is in.
 *
 * @param accountId who signed up; for a minor, the adult who represents them
 * @param minorId   the minor who comes; {@code null} when it is the adult
 */
public record Seat(UUID id, UUID workshopId, UUID accountId, UUID minorId, Instant at) {
}
