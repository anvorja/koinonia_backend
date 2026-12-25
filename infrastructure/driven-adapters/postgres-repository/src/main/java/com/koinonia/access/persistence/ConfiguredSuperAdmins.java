package com.koinonia.access.persistence;

import com.koinonia.access.model.gateways.SuperAdmins;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class ConfiguredSuperAdmins implements SuperAdmins {
    private final Set<String> subjects;

    ConfiguredSuperAdmins(@Value("${koinonia.access.super-admin-subjects:}") Set<String> subjects) {
        this.subjects = Set.copyOf(subjects);
    }

    @Override
    public boolean includes(String subject) {
        return subjects.contains(subject);
    }
}
