package com.koinonia.access.model;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Digital identity that signs in. It is not the administrative record of a person nor their community profile.
 */
public record Account(UUID id, String subject, String displayName, AccountStatus status,
                      VerificationStatus verification) {
    public static final int DISPLAY_NAME_MAX = 60;
    public static final int CODE_LENGTH = 8;

    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(verification, "verification");
    }

    /** Anyone who signs in for the first time starts as an unverified visitor. */
    public static Account visitor(UUID id, String subject) {
        return new Account(id, subject, null, AccountStatus.ACTIVE, VerificationStatus.NOT_STARTED);
    }

    public Optional<String> visibleName() {
        return Optional.ofNullable(displayName);
    }

    /** Names are chosen freely and can repeat; this short code tells two people with the same name apart. */
    public String code() {
        final String text = id.toString();
        return text.substring(text.length() - CODE_LENGTH).toUpperCase(Locale.ROOT);
    }

    public Account rename(String newName) {
        final String clean = newName == null ? "" : newName.strip().replaceAll("\\s+", " ");
        if (clean.isEmpty() || clean.length() > DISPLAY_NAME_MAX) {
            throw new InvalidDisplayNameException();
        }
        return new Account(id, subject, clean, status, verification);
    }

    public Account requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException();
        }
        return this;
    }

    public boolean isVerified() {
        return verification == VerificationStatus.VERIFIED;
    }

    public boolean canUseCommunity() {
        return status == AccountStatus.ACTIVE && isVerified();
    }
}
