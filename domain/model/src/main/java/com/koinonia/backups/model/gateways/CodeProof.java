package com.koinonia.backups.model.gateways;

import java.time.Instant;
import java.util.Optional;

/** When the person making the current request wrote the code of their authenticator app. */
public interface CodeProof {
    /** Empty when they signed in without it, or it is not known when. */
    Optional<Instant> writtenAt();
}
