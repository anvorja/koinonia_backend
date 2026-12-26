package com.koinonia.safety.model;

import java.util.UUID;

/** Someone who attends reports, with what they are in the church. */
public record Reviewer(UUID id, boolean pastor, boolean careTeam) {
}
