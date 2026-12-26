package com.koinonia.people.model;

import com.koinonia.privacy.Purpose;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * The only view of a person that the community can get. Phone, dates and official name have no place in it.
 *
 * @param memberSinceYear only the year, never the date
 */
public record CommunityProfile(UUID accountId, String displayName, String about, String neighborhood,
                               boolean member, Integer memberSinceYear, boolean baptized) {

    /** Decides whether someone can be seen. Any missing requirement hides them. */
    public static Visibility visibility(boolean inCommunity, boolean withheld, Set<Purpose> given,
                                        PersonalData own, OfficialRecord official, LocalDate today) {
        final LocalDate birthDate = birthDate(own, official);
        if (birthDate != null && !Age.isAdult(birthDate, today)) {
            return Visibility.UNDERAGE;
        }
        if (!given.contains(Purpose.COMMUNITY_PROFILE)) {
            return Visibility.HIDDEN;
        }
        if (withheld) {
            return Visibility.WITHHELD;
        }
        if (birthDate == null) {
            return Visibility.BIRTH_DATE_MISSING;
        }
        return inCommunity ? Visibility.VISIBLE : Visibility.NOT_VERIFIED;
    }

    /** What the church confirmed counts more than what the person wrote. */
    private static LocalDate birthDate(PersonalData own, OfficialRecord official) {
        if (official != null && official.facts().birthDate() != null) {
            return official.facts().birthDate();
        }
        return own == null ? null : own.birthDate();
    }

    public static CommunityProfile of(UUID accountId, String displayName, Set<Purpose> given, PersonalData own,
                                      OfficialRecord official) {
        final boolean showNeighborhood = own != null && given.contains(Purpose.COMMUNITY_NEIGHBORHOOD);
        final boolean showMembership = official != null && given.contains(Purpose.COMMUNITY_MEMBERSHIP);
        final boolean member = showMembership && official.facts().membership() == Membership.MEMBER;
        return new CommunityProfile(accountId, displayName, own == null ? null : own.about(),
                showNeighborhood ? own.neighborhood() : null, member,
                member && official.facts().memberSince() != null ? official.facts().memberSince().getYear() : null,
                showMembership && official.facts().baptism() == Baptism.CONFIRMED);
    }

    public enum Visibility {
        VISIBLE,
        HIDDEN,
        /** The church took it out of the community. */
        WITHHELD,
        NOT_VERIFIED,
        BIRTH_DATE_MISSING,
        UNDERAGE
    }
}
