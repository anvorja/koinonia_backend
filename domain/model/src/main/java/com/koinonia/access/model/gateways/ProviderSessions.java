package com.koinonia.access.model.gateways;

/** What stays open at the identity provider, such as the app on each phone. */
@FunctionalInterface
public interface ProviderSessions {
    /** The person proves who they are with their own access token, so nobody can do it for someone else. */
    void closeAll(String accessToken);
}
