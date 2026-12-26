package com.koinonia.access;

/** Someone who attends reports. The super administrator is neither a pastor nor part of the care team. */
public record Protector(Identity identity, boolean pastor, boolean careTeam) {
}
