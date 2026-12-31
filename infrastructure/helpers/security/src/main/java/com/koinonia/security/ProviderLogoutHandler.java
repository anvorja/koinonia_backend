package com.koinonia.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

/** Ends the session at the provider too, so the next person on a shared computer must sign in again. */
class ProviderLogoutHandler implements LogoutSuccessHandler {
    private final IdentityProperties identity;
    private final ProviderLogout provider;

    ProviderLogoutHandler(IdentityProperties identity, ProviderLogout provider) {
        this.identity = identity;
        this.provider = provider;
    }

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException {
        response.sendRedirect(authentication == null ? identity.webBaseUrl() : provider.address(authentication));
    }
}
