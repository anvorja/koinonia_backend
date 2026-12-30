package com.koinonia.planner.model;

import java.util.UUID;

/**
 * A home that someone offered and a pastor approved, or a group that already goes on. Nothing else ever gets here: the
 * will of who lives there is not a number that something else can make up for.
 *
 * @param room     how many may come, without who leads and who hosts
 * @param stepFree {@code false} also when it is not known
 * @param going    a group that already meets there
 * @param load     groups that this home already hosts
 */
public record Venue(UUID id, Spot spot, int room, boolean stepFree, boolean going, int load) {
}
