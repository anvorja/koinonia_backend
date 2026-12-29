package com.koinonia.privacy;

import java.util.Optional;

/** Public API of the privacy module: the policy in force, as anyone reads it. */
public interface PolicyText {
    Optional<String> inForce();
}
