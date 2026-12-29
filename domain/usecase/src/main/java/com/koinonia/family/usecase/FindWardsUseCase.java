package com.koinonia.family.usecase;

import com.koinonia.family.Ward;
import com.koinonia.family.Wards;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.gateways.MinorRepository;
import com.koinonia.people.MinorRecords;
import java.util.List;
import java.util.UUID;

public class FindWardsUseCase implements Wards {
    private final MinorRepository minors;
    private final MinorRecords records;

    public FindWardsUseCase(MinorRepository minors, MinorRecords records) {
        this.minors = minors;
        this.records = records;
    }

    @Override
    public List<Ward> of(UUID representative) {
        return minors.findByRepresentative(representative).stream()
                .filter(each -> each.status() == MinorStatus.CONFIRMED)
                .flatMap(each -> records.find(each.recordId()).stream())
                .map(each -> new Ward(each.id(), each.legalName().split("\\s+")[0])).distinct().toList();
    }
}
