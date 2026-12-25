package com.koinonia.people.model;

import java.util.UUID;

/**
 * What the church has confirmed about a person. It gives no permission and publishes nothing by itself.
 *
 * @param accountId  null while the person does not use the application
 * @param sourceCode identifies the person in the file they came from, so loading it again does not repeat them
 * @param reviewed   whether the person already looked at it and decided
 * @param version    grows with each change; 0 before the first one
 */
public record OfficialRecord(UUID id, UUID accountId, String sourceCode, RecordFacts facts, boolean reviewed,
                             int version) {

    /** Before the first change. */
    public static OfficialRecord empty(UUID accountId, String sourceCode) {
        return new OfficialRecord(UUID.randomUUID(), accountId, sourceCode, null, false, 0);
    }

    /** The state after one more change. */
    public OfficialRecord next(RecordFacts changed) {
        return new OfficialRecord(id, accountId, sourceCode, changed, reviewed, version + 1);
    }
}
