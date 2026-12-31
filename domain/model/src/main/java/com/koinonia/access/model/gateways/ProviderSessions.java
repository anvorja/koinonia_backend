package com.koinonia.access.model.gateways;

/** What stays open at the identity provider, such as the app on each phone. */
@FunctionalInterface
public interface ProviderSessions {
    void closeAll(String subject);
}
