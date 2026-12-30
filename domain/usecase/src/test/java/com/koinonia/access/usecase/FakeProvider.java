package com.koinonia.access.usecase;

import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.CredentialProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class FakeProvider implements CredentialProvider {
    final Map<String, String> passwords = new HashMap<>();
    final Map<String, Instant> unconfirmed = new HashMap<>();
    final List<String> expired = new ArrayList<>();
    final List<String> deleted = new ArrayList<>();
    final List<String> protectedOnes = new ArrayList<>();
    boolean chosen;
    boolean down;

    @Override
    public Optional<String> create(String email, String name, String temporaryPassword) {
        return passwords.putIfAbsent("sub-" + email, temporaryPassword) == null
                ? Optional.of("sub-" + email) : Optional.empty();
    }

    @Override
    public Optional<String> findUnused(String email) {
        return chosen ? Optional.empty() : Optional.of("sub-" + email);
    }

    @Override
    public boolean isUnused(String subject) {
        return !chosen;
    }

    @Override
    public boolean renew(String subject, String temporaryPassword) {
        return !chosen && passwords.put(subject, temporaryPassword) != null;
    }

    @Override
    public void expire(String subject) {
        if (down) {
            throw AccessException.unavailable();
        }
        expired.add(subject);
    }

    @Override
    public List<String> findUnconfirmed(Instant before) {
        return unconfirmed.entrySet().stream().filter(entry -> entry.getValue().isBefore(before))
                .map(Map.Entry::getKey).toList();
    }

    @Override
    public void delete(String subject) {
        if (down) {
            throw AccessException.unavailable();
        }
        deleted.add(subject);
        unconfirmed.remove(subject);
    }

    @Override
    public boolean removeAuthenticator(String subject) {
        return protectedOnes.remove(subject);
    }
}
