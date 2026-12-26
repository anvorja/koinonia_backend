package com.koinonia.people;

import java.util.UUID;

/** @param neighborhood {@code null} when the person does not show it */
public record CommunityMember(UUID id, String displayName, String neighborhood) {
}
