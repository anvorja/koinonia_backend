package com.koinonia.access.model.gateways;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** The identity provider, which keeps the passwords. Koinonía never does. */
public interface CredentialProvider {
    /**
     * Creates someone who must choose their own password the first time they sign in, before anything else.
     *
     * @return their subject, or empty when someone already uses that email
     */
    Optional<String> create(String email, String name, String temporaryPassword);

    /** Someone with that email who has not chosen a password yet. */
    Optional<String> findUnused(String email);

    /** @return {@code false}, without changing anything, when the person already chose their own password */
    boolean renew(String subject, String temporaryPassword);

    /** The temporary password stops working. Whoever already chose their own keeps it. */
    void expire(String subject);

    /** Who registered by themselves before that moment and never confirmed their email. */
    List<String> findUnconfirmed(Instant before);

    void delete(String subject);
}
