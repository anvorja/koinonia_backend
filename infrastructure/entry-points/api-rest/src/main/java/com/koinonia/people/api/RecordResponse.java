package com.koinonia.people.api;

import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import java.time.LocalDate;

record RecordResponse(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                      LocalDate memberSince, LocalDate baptizedOn, int version) {
    static RecordResponse of(OfficialRecord record) {
        return new RecordResponse(record.legalName(), record.birthDate(), record.membership(),
                record.attendingSince(), record.memberSince(), record.baptizedOn(), record.version());
    }
}
