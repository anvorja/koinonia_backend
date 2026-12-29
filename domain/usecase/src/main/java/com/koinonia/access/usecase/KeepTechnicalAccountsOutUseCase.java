package com.koinonia.access.usecase;

import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.gateways.SuperAdmins;

/** Who runs the platform sees the data of many people, so with that account they never take part as one more. */
public class KeepTechnicalAccountsOutUseCase {
    private final SuperAdmins superAdmins;

    public KeepTechnicalAccountsOutUseCase(SuperAdmins superAdmins) {
        this.superAdmins = superAdmins;
    }

    public void check(String subject) {
        if (superAdmins.includes(subject)) {
            throw RoleChangeException.technicalAccount();
        }
    }
}
