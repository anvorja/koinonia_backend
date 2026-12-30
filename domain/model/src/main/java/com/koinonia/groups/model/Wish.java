package com.koinonia.groups.model;

import java.time.Instant;

/**
 * Someone waits for a group. Nobody asks why they need it so.
 *
 * @param near     somewhere near their home
 * @param stepFree a place without stairs
 */
public record Wish(Instant since, boolean near, boolean stepFree) {
}
