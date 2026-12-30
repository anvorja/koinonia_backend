package com.koinonia.people;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Public API of the people module. It answers with the consent of each moment, so never keep it. */
public interface CommunityProfiles {
    /** Empty when the community may not see this person. It knows nothing about blocks. */
    Optional<CommunityMember> visible(UUID accountId);

    /** Of these people, those whom the community may see. */
    default Map<UUID, CommunityMember> visibleAmong(Collection<UUID> accountIds) {
        final Map<UUID, CommunityMember> found = new HashMap<>();
        accountIds.forEach(each -> visible(each).ifPresent(member -> found.put(each, member)));
        return found;
    }

    /** What the person wrote, while they let the church keep it. Show it only to whom they chose. */
    Optional<String> phone(UUID accountId);
}
