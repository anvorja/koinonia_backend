package com.koinonia.access.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The client that creates accounts at the provider. It is not the one that people use to sign in, and it can only
 * manage users.
 *
 * @param adminUri address to manage the realm, such as {@code https://id/admin/realms/koinonia}
 */
@ConfigurationProperties("koinonia.identity.accounts")
record AccountsClientProperties(String adminUri, String clientId, String clientSecret) {
    @Override
    public String toString() {
        return "AccountsClientProperties[" + clientId + "]";
    }
}
