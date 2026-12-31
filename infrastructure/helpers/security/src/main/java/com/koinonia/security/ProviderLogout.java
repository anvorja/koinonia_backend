package com.koinonia.security;

import com.koinonia.security.IdentityProperties.Provider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Where a browser goes to be forgotten by the provider. Closing the session here is not enough: the provider keeps its
 * own in the browser, and would let them in again without the password.
 */
public class ProviderLogout {
    private final IdentityProperties identity;
    private final String webClientId;

    ProviderLogout(IdentityProperties identity, String webClientId) {
        this.identity = identity;
        this.webClientId = webClientId;
    }

    /** It comes back to the start of the web app. */
    public String address(Authentication authentication) {
        final UriComponentsBuilder url = UriComponentsBuilder.fromUriString(identity.logoutUri())
                .queryParam("client_id", "{client}");
        if (identity.provider() == Provider.COGNITO) {
            return url.queryParam("logout_uri", "{back}").encode()
                    .buildAndExpand(webClientId, identity.webBaseUrl()).toUriString();
        }
        url.queryParam("post_logout_redirect_uri", "{back}");
        if (authentication.getPrincipal() instanceof OidcUser user) {
            return url.queryParam("id_token_hint", "{hint}").encode()
                    .buildAndExpand(webClientId, identity.webBaseUrl(), user.getIdToken().getTokenValue())
                    .toUriString();
        }
        return url.encode().buildAndExpand(webClientId, identity.webBaseUrl()).toUriString();
    }
}
