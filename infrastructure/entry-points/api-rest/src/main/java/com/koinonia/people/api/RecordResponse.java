package com.koinonia.people.api;

import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Figures;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordFacts;
import java.time.LocalDate;

/**
 * @param figures calculated today; null in the past states of the record
 */
record RecordResponse(String legalName, LocalDate birthDate, Membership membership, LocalDate attendingSince,
                      LocalDate memberSince, Baptism baptism, LocalDate baptizedOn, String email,
                      String neighborhood, String occupation, String campus, String address, boolean reviewed,
                      int version, Figures figures) {
    static RecordResponse of(OfficialRecord record, LocalDate today) {
        final RecordFacts facts = record.facts();
        return new RecordResponse(facts.legalName(), facts.birthDate(), facts.membership(), facts.attendingSince(),
                facts.memberSince(), facts.baptism(), facts.baptizedOn(), facts.email(), facts.neighborhood(),
                facts.occupation(), facts.campus(), facts.address(), record.reviewed(), record.version(),
                today == null ? null : Figures.of(facts, today));
    }
}
