package com.koinonia.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.security.IdentityProperties.Provider;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class SecondFactorTest {
    private static final List<GrantedAuthority> BEFORE = List.of(new SimpleGrantedAuthority("BEFORE"));

    @Test
    void onlyTheLevelOfTheSecondFactorCounts() {
        assertThat(proves(Provider.KEYCLOAK, Map.of("acr", "2"))).isTrue();
        assertThat(proves(Provider.KEYCLOAK, Map.of("acr", "1"))).isFalse();
        assertThat(proves(Provider.KEYCLOAK, Map.of("other", "2"))).isFalse();
    }

    @Test
    void cognitoNamesItsLevelsInItsOwnWay() {
        assertThat(proves(Provider.COGNITO, Map.of("acr", "urn:cognito:loa:4"))).isTrue();
        assertThat(proves(Provider.COGNITO, Map.of("acr", "urn:cognito:loa:3"))).isFalse();
        assertThat(proves(Provider.COGNITO, Map.of("acr", "2"))).isFalse();
    }

    private static boolean proves(Provider provider, Map<String, Object> claims) {
        final var after = SecondFactor.add(provider, () -> claims, BEFORE);
        assertThat(after).containsAll(BEFORE);
        return after.stream().anyMatch(authority -> SecondFactor.AUTHORITY.equals(authority.getAuthority()));
    }
}
