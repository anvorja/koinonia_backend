package com.koinonia.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.security.IdentityProperties.Provider;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class AccessTokenValidatorTest {
    private final AccessTokenValidator keycloak = new AccessTokenValidator(Provider.KEYCLOAK, List.of("mobile"));
    private final AccessTokenValidator cognito = new AccessTokenValidator(Provider.COGNITO, List.of("mobile"));

    @Test
    void acceptsAccessTokensOfOurClients() {
        assertThat(rejects(keycloak, Map.of("typ", "Bearer", "azp", "mobile"))).isFalse();
        assertThat(rejects(cognito, Map.of("token_use", "access", "client_id", "mobile"))).isFalse();
    }

    @Test
    void rejectsIdTokens() {
        assertThat(rejects(keycloak, Map.of("typ", "ID", "azp", "mobile"))).isTrue();
        assertThat(rejects(cognito, Map.of("token_use", "id", "aud", "mobile"))).isTrue();
    }

    @Test
    void rejectsTokensOfOtherClientsOrWithoutClient() {
        assertThat(rejects(keycloak, Map.of("typ", "Bearer", "azp", "other"))).isTrue();
        assertThat(rejects(cognito, Map.of("token_use", "access"))).isTrue();
    }

    private static boolean rejects(AccessTokenValidator validator, Map<String, Object> claims) {
        return validator.validate(Jwt.withTokenValue("t").header("alg", "RS256")
                .claims(all -> all.putAll(claims)).build()).hasErrors();
    }
}
