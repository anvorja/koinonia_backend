package com.koinonia.assistant.model;

/**
 * Everything that a company receives.
 *
 * @param stable  rules and approved texts, the same for everyone with the same roles
 * @param current what changes each day, such as the agenda
 */
public record Prompt(String stable, String current, String question) {
    public int letters() {
        return stable.length() + current.length() + question.length();
    }
}
