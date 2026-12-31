package com.koinonia.talents.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.people.CommunityMember;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentException;
import com.koinonia.talents.model.TalentSearch;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The community looks for who can help. Each person is asked again, through their consents, every time. */
public class FindTalentsUseCase {
    static final int PAGE = 20;
    static final int BATCH = 100;
    static final int MAX_BATCHES = 10;

    private final People people;
    private final Quotas quotas;
    private final CommunityProfiles profiles;
    private final Consents consents;
    private final Safeguards safeguards;
    private final TalentRepository talents;

    public FindTalentsUseCase(People people, Quotas quotas, CommunityProfiles profiles, Consents consents,
                              Safeguards safeguards, TalentRepository talents) {
        this.people = people;
        this.quotas = quotas;
        this.profiles = profiles;
        this.consents = consents;
        this.safeguards = safeguards;
        this.talents = talents;
    }

    /** @param after where the previous page ended; {@code null} for the first one */
    public Page search(String subject, TalentSearch search, UUID after) {
        final UUID caller = reader(subject);
        quotas.searchTalents(subject);
        final Map<UUID, Optional<CommunityMember>> seen = new HashMap<>();
        final List<Found> found = new ArrayList<>();
        UUID last = after;
        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            final List<Talent> candidates = talents.search(search, last, BATCH);
            final List<UUID> unknown = candidates.stream().map(Talent::accountId).distinct()
                    .filter(each -> !seen.containsKey(each)).toList();
            final Map<UUID, CommunityMember> visible = visibleTo(caller, unknown);
            unknown.forEach(each -> seen.put(each, Optional.ofNullable(visible.get(each))));
            for (final Talent talent : candidates) {
                last = talent.id();
                final Optional<CommunityMember> owner = seen.get(talent.accountId());
                if (owner.filter(member -> livesIn(member, search.neighborhood())).isPresent()) {
                    found.add(new Found(talent, owner.get()));
                    if (found.size() == PAGE) {
                        return new Page(found, last);
                    }
                }
            }
            if (candidates.size() < BATCH) {
                return new Page(found, null);
            }
        }
        return new Page(found, last);
    }

    /** Empty also when the person does not show them. */
    public List<Talent> ofPerson(String subject, UUID accountId) {
        final UUID caller = reader(subject);
        return caller.equals(accountId) || visibleTo(caller, accountId).isPresent()
                ? shown(accountId).map(member -> talents.findByAccount(accountId)).orElse(List.of()) : List.of();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = people.caller(subject).id();
        if (!people.mayLook(subject)) {
            throw TalentException.onlyCommunity();
        }
        return caller;
    }

    UUID requireCommunity(String subject) {
        final UUID caller = people.caller(subject).id();
        if (!people.isInCommunity(caller)) {
            throw TalentException.onlyCommunity();
        }
        return caller;
    }

    Optional<CommunityMember> shown(UUID accountId) {
        return consents.given(accountId).contains(Purpose.COMMUNITY_TALENTS) ? profiles.visible(accountId)
                : Optional.empty();
    }

    private Map<UUID, CommunityMember> visibleTo(UUID caller, List<UUID> others) {
        final Map<UUID, Set<Purpose>> given = consents.givenBy(others);
        final Set<UUID> apart = safeguards.apartFrom(caller, others);
        return profiles.visibleAmong(others.stream().filter(each -> !each.equals(caller) && !apart.contains(each))
                .filter(each -> given.get(each).contains(Purpose.COMMUNITY_TALENTS)).toList());
    }

    /** Nobody finds themselves here. */
    Optional<CommunityMember> visibleTo(UUID caller, UUID accountId) {
        return caller.equals(accountId) || safeguards.areApart(caller, accountId) ? Optional.empty()
                : shown(accountId);
    }

    /** Someone who does not show the neighborhood is never found by it. */
    private static boolean livesIn(CommunityMember member, String neighborhood) {
        return neighborhood == null
                || member.neighborhood() != null && plain(member.neighborhood()).contains(plain(neighborhood));
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    public record Found(Talent talent, CommunityMember owner) {
    }

    /** @param next {@code null} when there is nothing else */
    public record Page(List<Found> found, UUID next) {
    }
}
