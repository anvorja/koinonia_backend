package com.koinonia.access.model.gateways;

import java.util.Optional;

/**
 * The authenticator apps of people, for a provider without its own page to set them up. The person proves who they are
 * with their own access token, so nobody can do it for someone else.
 */
public interface SecondFactorDevices {
    /** @return the email of the person when they have no app yet; empty when they already have one */
    Optional<String> findPending(String accessToken);

    /** @return the key for the app. Asking again replaces a key that was never confirmed */
    String begin(String accessToken);

    /** @return {@code false} when the code is not the one of the app */
    boolean confirm(String accessToken, String code);
}
