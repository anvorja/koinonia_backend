package com.koinonia.security;

import com.koinonia.security.IdentityProperties.Provider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.web.util.UriComponentsBuilder;

/** Ends the session at the provider too, so the next person on a shared computer must sign in again. */
class ProviderLogoutHandler implements LogoutSuccessHandler {
    private final IdentityProperties identity;
    private final String webClientId;

    ProviderLogoutHandler(IdentityProperties identity, String webClientId) {
        this.identity = identity;
        this.webClientId = webClientId;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException {
        response.sendRedirect(authentication == null ? identity.webBaseUrl() : providerUrl(authentication));
    }

    private String providerUrl(Authentication authentication) {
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
