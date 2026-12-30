package com.koinonia.access.usecase;

import com.koinonia.access.model.gateways.ProviderSessions;
import com.koinonia.access.model.gateways.WebSessions;

/** Before a password changes, everywhere someone could still be signed in with the old one is closed. */
public class EndSessionsUseCase {
    private final ProviderSessions provider;
    private final WebSessions browsers;

    public EndSessionsUseCase(ProviderSessions provider, WebSessions browsers) {
        this.provider = provider;
        this.browsers = browsers;
    }

    /** The provider goes first: if it does not answer, nothing changes and the person may try again. */
    public void endAll(String subject, String accessToken) {
        provider.closeAll(accessToken);
        browsers.closeAll(subject);
    }
}
