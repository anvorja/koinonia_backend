package com.koinonia.visits.api;

import com.koinonia.people.HomeAddresses;

/** @param phone {@code null} when the person does not let the church call them */
record AddressResponse(String address, String phone) {
    static AddressResponse of(HomeAddresses.Resident resident) {
        return new AddressResponse(resident.address(), resident.phone());
    }
}
