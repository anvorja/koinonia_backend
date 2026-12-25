package com.koinonia.welcome.model;

import java.util.Objects;

/** Institutional content approved by the church and readable by anyone. */
public record WelcomeContent(String slug, String title, String summary, String body) {
    public WelcomeContent {
        Objects.requireNonNull(slug, "slug");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(summary, "summary");
        Objects.requireNonNull(body, "body");
    }
}
