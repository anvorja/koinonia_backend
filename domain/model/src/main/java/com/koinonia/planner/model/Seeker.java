package com.koinonia.planner.model;

import java.util.UUID;

/**
 * Someone who waits for a group.
 *
 * @param near     needs somewhere near their home
 * @param stepFree needs a place without stairs
 */
public record Seeker(UUID id, Spot spot, boolean near, boolean stepFree) {
}
