package com.koinonia.access.identity;

import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.SecondFactorDevices;
import java.util.Optional;

/** Keycloak helps people to set up their app in its own pages, so there is nothing to do here. */
class ProviderDevices implements SecondFactorDevices {
    @Override
    public Optional<String> findPending(String accessToken) {
        return Optional.empty();
    }

    @Override
    public String begin(String accessToken) {
        throw AccessException.secondFactorReady();
    }

    @Override
    public boolean confirm(String accessToken, String code) {
        return false;
    }
}
