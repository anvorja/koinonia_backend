package com.koinonia.access.model.gateways;

/** How the person making the current request signed in. */
public interface SignIn {
    /** Whether they proved something else than their password, such as a code from their phone. */
    boolean hasSecondFactor();
}
