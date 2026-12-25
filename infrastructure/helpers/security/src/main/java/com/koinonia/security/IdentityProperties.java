package com.koinonia.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Everything that changes between identity providers.
 *
 * @param provider        provider in use; Keycloak locally and Cognito in the cloud
 * @param issuerUri       issuer of the access tokens
 * @param apiClientIds    clients whose access tokens the API accepts (the mobile app)
 * @param webBaseUrl      origin of the web app, where people return after signing in or out
 * @param logoutUri       sign out page of the provider
 */
@Validated
@ConfigurationProperties("koinonia.identity")
public record IdentityProperties(
        @NotNull Provider provider,
        @NotBlank String issuerUri,
        @NotEmpty List<@NotBlank String> apiClientIds,
        @NotBlank String webBaseUrl,
        @NotBlank String logoutUri) {

    public enum Provider {
        KEYCLOAK,
        COGNITO
    }
}
