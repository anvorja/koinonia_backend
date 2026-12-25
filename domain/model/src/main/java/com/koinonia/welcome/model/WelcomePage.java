package com.koinonia.welcome.model;

import java.time.Instant;

/**
 * One of the first steps as who prepares them sees it.
 *
 * @param approved last text that was approved, or {@code null}
 * @param visible  whether anyone can read the approved text now
 * @param draft    what waits for approval, or {@code null}
 */
public record WelcomePage(String slug, WelcomeText approved, Instant approvedAt, boolean visible, WelcomeDraft draft) {
}
