package com.koinonia.security;

import com.koinonia.security.IdentityProperties.Provider;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.ClaimAccessor;

/**
 * Reads from the token of the provider whether the person used a second factor, and turns it into an authority.
 * Both answer with the level of the sign in ({@code acr}), each with its own names.
 */
public final class SecondFactor {
    public static final String AUTHORITY = "SECOND_FACTOR";
    /** Password plus a code, in the sign in flow of the realm. */
    static final String KEYCLOAK_LEVEL = "2";
    /** Password plus a code of an authenticator app. The levels below it do not prove as much. */
    static final String COGNITO_LEVEL = "urn:cognito:loa:4";

    private SecondFactor() {
    }

    static Set<GrantedAuthority> add(Provider provider, ClaimAccessor token,
                                     Collection<? extends GrantedAuthority> authorities) {
        final Set<GrantedAuthority> all = new HashSet<>(authorities);
        if ((provider == Provider.COGNITO ? COGNITO_LEVEL : KEYCLOAK_LEVEL).equals(token.getClaimAsString("acr"))) {
            all.add(new SimpleGrantedAuthority(AUTHORITY));
        }
        return all;
    }
}
