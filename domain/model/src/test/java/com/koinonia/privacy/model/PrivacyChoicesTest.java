package com.koinonia.privacy.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.privacy.Purpose;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrivacyChoicesTest {
    private static final Policy FIRST = policy(1);

    @Test
    void nothingIsGivenUntilThePersonDecides() {
        final PrivacyChoices fresh = new PrivacyChoices(List.of(), List.of(FIRST));
        assertThat(fresh.given()).isEmpty();
        assertThat(fresh.status(Purpose.PERSONAL_DATA)).isEqualTo(ConsentStatus.NOT_GIVEN);
        assertThat(fresh.grant(Purpose.PERSONAL_DATA, 1)).containsExactly(Purpose.PERSONAL_DATA);
        assertThat(fresh.withdraw(Purpose.PERSONAL_DATA)).isEmpty();
    }

    @Test
    void acceptingNeedsThePublishedVersionAndWhatItDependsOn() {
        final PrivacyChoices fresh = new PrivacyChoices(List.of(), List.of(FIRST, policy(2)));
        assertCode("POLICY_CHANGED", () -> fresh.grant(Purpose.PERSONAL_DATA, 1));
        assertCode("POLICY_CHANGED", () -> fresh.grant(Purpose.PERSONAL_DATA, null));
        assertCode("CONSENT_NEEDS_ANOTHER", () -> fresh.grant(Purpose.COMMUNITY_PROFILE, 2));
        assertCode("POLICY_NOT_PUBLISHED",
                () -> new PrivacyChoices(List.of(), List.of()).grant(Purpose.PERSONAL_DATA, 1));
    }

    @Test
    void whatThePolicyDoesNotExplainIsNotOffered() {
        final PrivacyChoices silent = new PrivacyChoices(List.of(), List.of(FIRST));
        assertThat(silent.offered()).contains(Purpose.PERSONAL_DATA).doesNotContain(Purpose.ASSISTANT);
        assertCode("POLICY_DOES_NOT_EXPLAIN", () -> silent.grant(Purpose.ASSISTANT, 1));
        final PrivacyChoices clear = new PrivacyChoices(List.of(), List.of(FIRST,
                new Policy(2, "Política", "Texto\n\nAsistente\nLo que escribes", Instant.EPOCH, Set.of())));
        assertThat(clear.offered()).containsExactly(Purpose.values());
        assertThat(clear.grant(Purpose.ASSISTANT, 2)).containsExactly(Purpose.ASSISTANT);
    }

    @Test
    void withdrawingTakesWhatDependsOnItButNothingElse() {
        final PrivacyChoices all = choices(List.of(FIRST), Purpose.values());
        assertThat(all.given()).containsExactlyInAnyOrder(Purpose.values());
        assertThat(all.grant(Purpose.PERSONAL_DATA, 1)).isEmpty();
        assertThat(all.withdraw(Purpose.COMMUNITY_PROFILE)).containsExactly(Purpose.COMMUNITY_PROFILE,
                Purpose.COMMUNITY_NEIGHBORHOOD, Purpose.COMMUNITY_MEMBERSHIP, Purpose.COMMUNITY_TALENTS,
                Purpose.COMMUNITY_NEARBY);
        assertThat(all.withdraw(Purpose.PERSONAL_DATA)).hasSize(Purpose.values().length - 1)
                .doesNotContain(Purpose.ASSISTANT);
        assertThat(all.withdraw(Purpose.ASSISTANT)).containsExactly(Purpose.ASSISTANT);
    }

    @Test
    void aVersionThatChangesAPurposeAsksForItAgain() {
        final PrivacyChoices choices = choices(List.of(FIRST, policy(2, Purpose.COMMUNITY_PROFILE)),
                Purpose.PERSONAL_DATA, Purpose.COMMUNITY_PROFILE, Purpose.COMMUNITY_NEIGHBORHOOD);
        assertThat(choices.given()).containsExactly(Purpose.PERSONAL_DATA);
        assertThat(choices.status(Purpose.COMMUNITY_PROFILE)).isEqualTo(ConsentStatus.RENEWAL_NEEDED);
        assertThat(choices.status(Purpose.COMMUNITY_NEIGHBORHOOD)).isEqualTo(ConsentStatus.RENEWAL_NEEDED);
        assertThat(choices.grant(Purpose.COMMUNITY_PROFILE, 2)).containsExactly(Purpose.COMMUNITY_PROFILE);
    }

    @Test
    void theLastDecisionCounts() {
        final List<ConsentEvent> events = new ArrayList<>(List.of(event(Purpose.PERSONAL_DATA, true)));
        events.add(event(Purpose.PERSONAL_DATA, false));
        final PrivacyChoices choices = new PrivacyChoices(events, List.of(FIRST));
        assertThat(choices.status(Purpose.PERSONAL_DATA)).isEqualTo(ConsentStatus.WITHDRAWN);
        assertThat(choices.withdraw(Purpose.PERSONAL_DATA)).isEmpty();
    }

    private static PrivacyChoices choices(List<Policy> policies, Purpose... given) {
        return new PrivacyChoices(List.of(given).stream().map(purpose -> event(purpose, true)).toList(), policies);
    }

    private static ConsentEvent event(Purpose purpose, boolean granted) {
        final UUID someone = UUID.randomUUID();
        return new ConsentEvent(someone, purpose, granted, 1, ConsentEvent.Origin.WEB, someone, Instant.EPOCH);
    }

    private static Policy policy(int version, Purpose... renews) {
        return new Policy(version, "Política", "Texto", Instant.EPOCH, Set.of(renews));
    }

    private static void assertCode(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(PrivacyException.class).extracting("code").isEqualTo(code);
    }
}
