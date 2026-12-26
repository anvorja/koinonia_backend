package com.koinonia.people;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the people module: ages, and the official records of those under 18. */
public interface MinorRecords {
    /** With the birth date that the church confirmed or, without it, the one the person wrote. Unknown is no. */
    boolean isAdult(UUID accountId);

    /** Empty when it does not exist, when the birth date is unknown, and from the day the person is 18. */
    Optional<MinorRecord> find(UUID recordId);

    /** Records that could be of this minor. It leaves evidence of who looked at them. */
    List<MinorRecord> similar(String legalName, LocalDate birthDate, UUID readBy);

    /**
     * Creates the record in the current transaction. It has no account.
     *
     * @param support what the office saw
     * @param anyway  the office already looked at the records that seem to be of the same person
     */
    UUID register(String legalName, LocalDate birthDate, String support, UUID keeper, boolean anyway);
}
