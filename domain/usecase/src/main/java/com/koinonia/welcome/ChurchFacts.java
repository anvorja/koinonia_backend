package com.koinonia.welcome;

import java.util.List;

/** Public API of the welcome module: what the office keeps up to date about the church, as it is today. */
public interface ChurchFacts {
    /** Always the same titles. When the office has not written one, its text says so. */
    List<Fact> today();

    record Fact(String title, String text) {
    }
}
