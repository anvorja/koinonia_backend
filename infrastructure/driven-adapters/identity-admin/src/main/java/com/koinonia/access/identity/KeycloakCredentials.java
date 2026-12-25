package com.koinonia.access.identity;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.CredentialProvider;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Keycloak asks for a new password by itself after a temporary one, before giving any token. */
class KeycloakCredentials implements CredentialProvider {
    private static final Logger log = LoggerFactory.getLogger(KeycloakCredentials.class);
    private static final String CHANGE_PENDING = "UPDATE_PASSWORD";
    private static final ParameterizedTypeReference<List<User>> USERS = new ParameterizedTypeReference<>() {
    };

    private final RestClient http;
    private final AccountsClientProperties client;
    private final String tokenUri;

    KeycloakCredentials(RestClient.Builder http, AccountsClientProperties client, String issuerUri) {
        this.http = http.build();
        this.client = client;
        this.tokenUri = issuerUri + "/protocol/openid-connect/token";
    }

    @Override
    public Optional<String> create(String email, String name, String temporaryPassword) {
        final String[] words = name.split(" ", 2);
        return asking(() -> {
            try {
                final URI created = http.post().uri(client.adminUri() + "/users").headers(this::authorize)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("username", email, "email", email, "enabled", true, "firstName", words[0],
                                "lastName", words[words.length - 1],
                                "credentials", List.of(password(temporaryPassword))))
                        .retrieve().toBodilessEntity().getHeaders().getLocation();
                final String path = created.getPath();
                return Optional.of(path.substring(path.lastIndexOf('/') + 1));
            } catch (HttpClientErrorException.Conflict taken) {
                return Optional.empty();
            }
        });
    }

    @Override
    public Optional<String> findUnused(String email) {
        return asking(() -> http.get().uri(client.adminUri() + "/users?exact=true&email={email}", email)
                .headers(this::authorize).retrieve().body(USERS).stream()
                .filter(User::isUnused).map(User::id).findFirst());
    }

    @Override
    public boolean renew(String subject, String temporaryPassword) {
        return asking(() -> {
            final User user = http.get().uri(client.adminUri() + "/users/{id}", subject).headers(this::authorize)
                    .retrieve().body(User.class);
            if (!user.isUnused()) {
                return false;
            }
            http.put().uri(client.adminUri() + "/users/{id}/reset-password", subject).headers(this::authorize)
                    .contentType(MediaType.APPLICATION_JSON).body(password(temporaryPassword))
                    .retrieve().toBodilessEntity();
            return true;
        });
    }

    private static Map<String, Object> password(String temporaryPassword) {
        return Map.of("type", "password", "value", temporaryPassword, "temporary", true);
    }

    private void authorize(HttpHeaders headers) {
        final MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", client.clientId());
        form.add("client_secret", client.clientSecret());
        headers.setBearerAuth(http.post().uri(tokenUri).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(Token.class).accessToken());
    }

    /** The log says what failed, never the body: it could have a password. */
    private static <T> T asking(Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientException error) {
            log.error("The identity provider refused or did not answer: {}",
                    error instanceof HttpClientErrorException refused ? refused.getStatusCode() : error.getClass());
            throw AccessException.unavailable();
        }
    }

    private record Token(@JsonProperty("access_token") String accessToken) {
    }

    private record User(String id, List<String> requiredActions) {
        boolean isUnused() {
            return requiredActions != null && requiredActions.contains(CHANGE_PENDING);
        }
    }
}
