package com.koinonia.people.model;

import java.util.Map;

/**
 * How many official records there are of each kind. Exact: {@link com.koinonia.shared.SmallCells} decides what is
 * shown.
 */
public record RecordTotals(int people, Map<Membership, Integer> membership, Map<Baptism, Integer> baptism,
                           Map<Missing, Integer> missing) {

    /** What a record needs to be useful. */
    public enum Missing {
        BIRTH_DATE,
        EMAIL,
        NEIGHBORHOOD,
        /** Nobody uses the application with it. */
        ACCOUNT,
        /** Has an account, but has not looked at what the church wrote. */
        REVIEW
    }
}
