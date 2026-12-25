package com.koinonia.welcome.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Text that waits for approval. What was approved before stays in public meanwhile.
 *
 * @param version what the approver read is exactly what is published
 */
public record WelcomeDraft(String slug, WelcomeText text, UUID writtenBy, Instant writtenAt, int version) {
}
