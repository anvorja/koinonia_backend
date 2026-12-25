package com.koinonia.security;

import com.koinonia.security.IdentityProperties.Provider;
import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Accepts only access tokens issued to our own clients. ID tokens are rejected.
 * Cognito marks the use in {@code token_use} and the client in {@code client_id} (it sends no {@code aud});
 * Keycloak uses {@code typ} and {@code azp}.
 */
class AccessTokenValidator implements OAuth2TokenValidator<Jwt> {
    private static final OAuth2Error INVALID =
            new OAuth2Error("invalid_token", "The token is not an access token of an allowed client", null);

    private final String useClaim;
    private final String accessUse;
    private final String clientClaim;
    private final List<String> allowedClients;

    AccessTokenValidator(Provider provider, List<String> allowedClients) {
        final boolean cognito = provider == Provider.COGNITO;
        this.useClaim = cognito ? "token_use" : "typ";
        this.accessUse = cognito ? "access" : "Bearer";
        this.clientClaim = cognito ? "client_id" : "azp";
        this.allowedClients = List.copyOf(allowedClients);
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        final String client = token.getClaimAsString(clientClaim);
        final boolean valid = accessUse.equals(token.getClaimAsString(useClaim))
                && client != null && allowedClients.contains(client);
        return valid ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(INVALID);
    }
}
