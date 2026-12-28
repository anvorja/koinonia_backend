package com.koinonia.events.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone who plans to come. Only the office reads who they are.
 *
 * @param came what the office wrote down; {@code null} when nothing
 */
public record SignUp(UUID eventId, UUID accountId, Instant signedAt, Boolean came) {
}
