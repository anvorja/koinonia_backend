package com.koinonia.planner.model;

import java.util.List;

/** Those who live together, or one person alone. They go to the same home. */
public record Party(List<Seeker> people) {
    public Party {
        people = List.copyOf(people);
        if (people.isEmpty()) {
            throw new IllegalArgumentException("A party has someone");
        }
    }

    int size() {
        return people.size();
    }

    Spot spot() {
        return people.getFirst().spot();
    }

    boolean near() {
        return people.stream().anyMatch(Seeker::near);
    }

    boolean stepFree() {
        return people.stream().anyMatch(Seeker::stepFree);
    }
}
