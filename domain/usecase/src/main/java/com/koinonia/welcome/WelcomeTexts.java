package com.koinonia.welcome;

import java.util.List;

/** Public API of the welcome module: what the church approved to tell anyone. */
public interface WelcomeTexts {
    List<Text> approved();

    record Text(String title, String body) {
    }
}
