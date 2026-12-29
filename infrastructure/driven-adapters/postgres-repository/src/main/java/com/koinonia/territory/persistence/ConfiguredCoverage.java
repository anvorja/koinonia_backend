package com.koinonia.territory.persistence;

import com.koinonia.territory.model.gateways.CoverageSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The server does not start with a number that would flag every area. */
@Component
class ConfiguredCoverage implements CoverageSettings {
    private final int needed;

    ConfiguredCoverage(@Value("${koinonia.territory.interested-needed}") int needed) {
        if (needed < 1) {
            throw new IllegalStateException("koinonia.territory.interested-needed must be positive");
        }
        this.needed = needed;
    }

    @Override
    public int needed() {
        return needed;
    }
}
